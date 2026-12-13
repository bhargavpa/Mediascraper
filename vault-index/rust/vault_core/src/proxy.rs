use ureq::ResponseExt;
use std::collections::{HashMap, HashSet};
use std::io::{BufRead, BufReader, Read, Write};
use std::net::{TcpListener, TcpStream};
use std::sync::atomic::{AtomicBool, AtomicU16, AtomicU64, Ordering};
use std::sync::{Arc, Condvar, Mutex, OnceLock};
use std::thread;
use std::time::{Duration, Instant};

const CHUNK_SIZE: usize = 512 * 1024;
const READ_AHEAD_CHUNKS: u64 = 4;
const MAX_CACHE_BYTES: usize = 24 * 1024 * 1024;
const TARGET_TTL: Duration = Duration::from_secs(25 * 60);

#[derive(Clone, Debug)]
struct ResolvedTarget {
    original_url: String,
    resolved_url: String,
    content_length: i64,
    content_type: String,
    supports_ranges: bool,
    resolved_at: Instant,
}

#[derive(Hash, Eq, PartialEq, Clone, Debug)]
struct ChunkKey {
    url: String,
    idx: u64,
}

struct ChunkEntry {
    bytes: Arc<Vec<u8>>,
    last_used: u64,
}

#[derive(Default)]
struct LruCache {
    map: HashMap<ChunkKey, ChunkEntry>,
    total_bytes: usize,
    tick: u64,
}

impl LruCache {
    fn get(&mut self, key: &ChunkKey) -> Option<Arc<Vec<u8>>> {
        if let Some(entry) = self.map.get_mut(key) {
            self.tick += 1;
            entry.last_used = self.tick;
            return Some(entry.bytes.clone());
        }
        None
    }

    fn put(&mut self, key: ChunkKey, bytes: Arc<Vec<u8>>) {
        let len = bytes.len();
        if let Some(old) = self.map.remove(&key) {
            self.total_bytes = self.total_bytes.saturating_sub(old.bytes.len());
        }
        self.tick += 1;
        self.map.insert(
            key,
            ChunkEntry {
                bytes,
                last_used: self.tick,
            },
        );
        self.total_bytes += len;

        while self.total_bytes > MAX_CACHE_BYTES && !self.map.is_empty() {
            let eldest_key = self
                .map
                .iter()
                .min_by_key(|(_, v)| v.last_used)
                .map(|(k, _)| k.clone());
            if let Some(k) = eldest_key {
                if let Some(removed) = self.map.remove(&k) {
                    self.total_bytes = self.total_bytes.saturating_sub(removed.bytes.len());
                }
            } else {
                break;
            }
        }
    }

    fn clear(&mut self) {
        self.map.clear();
        self.total_bytes = 0;
    }
}

struct ProxyState {
    agent: ureq::Agent,
    targets: Mutex<HashMap<String, ResolvedTarget>>,
    chunks: Mutex<LruCache>,
    inflight_chunks: Mutex<HashSet<ChunkKey>>,
    inflight_targets: Mutex<HashMap<String, Arc<(Mutex<Option<Result<ResolvedTarget, String>>>, Condvar)>>>,
    playlists: Mutex<HashMap<String, String>>,
    started: AtomicBool,
    port: AtomicU16,
    cache_hits: AtomicU64,
    bytes_fetched: AtomicU64,
}

static PROXY: OnceLock<Arc<ProxyState>> = OnceLock::new();

fn proxy() -> &'static Arc<ProxyState> {
    PROXY.get_or_init(|| {
        let config = ureq::Agent::config_builder()
            .timeout_connect(Some(Duration::from_secs(20)))
            .timeout_recv_response(Some(Duration::from_secs(30)))
            .timeout_recv_body(Some(Duration::from_secs(60)))
            .http_status_as_error(false)
            .build();
        let agent = ureq::Agent::new_with_config(config);
        Arc::new(ProxyState {
            agent,
            targets: Mutex::new(HashMap::new()),
            chunks: Mutex::new(LruCache::default()),
            inflight_chunks: Mutex::new(HashSet::new()),
            inflight_targets: Mutex::new(HashMap::new()),
            playlists: Mutex::new(HashMap::new()),
            started: AtomicBool::new(false),
            port: AtomicU16::new(0),
            cache_hits: AtomicU64::new(0),
            bytes_fetched: AtomicU64::new(0),
        })
    })
}

pub fn ensure_started() -> u16 {
    let p = proxy();
    let existing = p.port.load(Ordering::Acquire);
    if existing > 0 {
        return existing;
    }
    if p.started
        .compare_exchange(false, true, Ordering::AcqRel, Ordering::Acquire)
        .is_err()
    {
        for _ in 0..50 {
            let pt = p.port.load(Ordering::Acquire);
            if pt > 0 {
                return pt;
            }
            thread::sleep(Duration::from_millis(5));
        }
        return p.port.load(Ordering::Acquire);
    }

    match TcpListener::bind("127.0.0.1:0") {
        Ok(listener) => {
            let bound = listener.local_addr().map(|a| a.port()).unwrap_or(0);
            p.port.store(bound, Ordering::Release);
            let st = p.clone();
            thread::Builder::new()
                .name("vault-rust-proxy".into())
                .spawn(move || {
                    for stream in listener.incoming() {
                        match stream {
                            Ok(sock) => {
                                let s = st.clone();
                                thread::spawn(move || {
                                    let _ = handle_client(&s, sock);
                                });
                            }
                            Err(_) => break,
                        }
                    }
                })
                .ok();
            bound
        }
        Err(_) => {
            p.started.store(false, Ordering::Release);
            0
        }
    }
}

pub fn prewarm(url: &str) {
    if url.trim().is_empty() || url.starts_with("http://127.0.0.1:") {
        return;
    }
    let _ = ensure_started();
    let st = proxy().clone();
    let owned = url.to_string();
    thread::spawn(move || {
        if let Ok(target) = resolve_target(&st, &owned, false) {
            if target.supports_ranges && target.content_length > 0 {
                let st2 = st.clone();
                let t2 = target.clone();
                thread::spawn(move || {
                    let _ = fetch_chunk(&st2, &t2, 0);
                });
                if target.content_length > (CHUNK_SIZE as i64) * 2 {
                    let last_idx = ((target.content_length - 1) as u64) / (CHUNK_SIZE as u64);
                    let _ = fetch_chunk(&st, &target, last_idx);
                }
            }
        }
    });
}

pub fn publish_playlist(slug: &str, m3u8: &str) {
    let _ = ensure_started();
    if let Ok(mut guard) = proxy().playlists.lock() {
        guard.insert(slug.to_string(), m3u8.to_string());
    }
}

pub fn clear_cache() {
    if let Ok(mut guard) = proxy().chunks.lock() {
        guard.clear();
    }
    if let Ok(mut guard) = proxy().targets.lock() {
        guard.clear();
    }
}

pub fn stats() -> (u64, u64) {
    let p = proxy();
    (
        p.cache_hits.load(Ordering::Relaxed),
        p.bytes_fetched.load(Ordering::Relaxed),
    )
}

fn canonical_archive_download(url: &str) -> Option<String> {
    let idx = url.find("/items/")?;
    if !url.to_ascii_lowercase().contains("archive.org/")
        || url
            .to_ascii_lowercase()
            .starts_with("https://archive.org/download/")
    {
        return None;
    }
    let tail = url[idx + "/items/".len()..].trim_start_matches('/');
    if tail.is_empty() {
        return None;
    }
    Some(format!("https://archive.org/download/{}", tail))
}

fn resolve_mime(header_ct: Option<&str>, url: &str) -> String {
    if let Some(ct) = header_ct {
        let base = ct.split(';').next().unwrap_or("").trim();
        if !base.is_empty() && base != "application/octet-stream" {
            return base.to_string();
        }
    }
    let clean = url.split('?').next().unwrap_or(url).to_ascii_lowercase();
    if clean.ends_with(".mkv") {
        "video/x-matroska"
    } else if clean.ends_with(".mp4") || clean.ends_with(".m4v") {
        "video/mp4"
    } else if clean.ends_with(".webm") {
        "video/webm"
    } else if clean.ends_with(".flac") {
        "audio/flac"
    } else if clean.ends_with(".mp3") {
        "audio/mpeg"
    } else if clean.ends_with(".m4a") || clean.ends_with(".aac") {
        "audio/mp4"
    } else if clean.ends_with(".wav") {
        "audio/wav"
    } else if clean.ends_with(".m3u8") {
        "application/vnd.apple.mpegurl"
    } else {
        "application/octet-stream"
    }
    .to_string()
}

fn probe_single(st: &ProxyState, original_url: &str, target_url: &str) -> Option<ResolvedTarget> {
    if let Ok(resp) = st
        .agent
        .head(target_url)
        .header("User-Agent", "VaultIndex/2.4")
        .call()
    {
        let status = resp.status().as_u16();
        if (200..300).contains(&status) {
            let final_url = resp.get_uri().to_string();
            let len = resp
                .headers()
                .get("content-length")
                .and_then(|v| v.to_str().ok())
                .and_then(|s| s.parse::<i64>().ok())
                .unwrap_or(-1);
            let accept_ranges = resp
                .headers()
                .get("accept-ranges")
                .and_then(|v| v.to_str().ok())
                .map(|s| s.to_ascii_lowercase().contains("bytes"))
                .unwrap_or(false);
            let ct = resolve_mime(
                resp.headers().get("content-type").and_then(|v| v.to_str().ok()),
                &final_url,
            );
            if len > 0 {
                return Some(ResolvedTarget {
                    original_url: original_url.to_string(),
                    resolved_url: final_url.clone(),
                    content_length: len,
                    content_type: ct,
                    supports_ranges: accept_ranges || final_url.contains("archive.org"),
                    resolved_at: Instant::now(),
                });
            }
        }
    }

    if let Ok(resp) = st
        .agent
        .get(target_url)
        .header("Range", "bytes=0-0")
        .header("User-Agent", "VaultIndex/2.4")
        .call()
    {
        let status = resp.status().as_u16();
        if !(200..300).contains(&status) {
            return None;
        }
        let final_url = resp.get_uri().to_string();
        let total_cr = resp
            .headers()
            .get("content-range")
            .and_then(|v| v.to_str().ok())
            .and_then(|s| s.rsplit('/').next())
            .and_then(|s| s.parse::<i64>().ok());
        let len = total_cr.unwrap_or_else(|| {
            resp.headers()
                .get("content-length")
                .and_then(|v| v.to_str().ok())
                .and_then(|s| s.parse::<i64>().ok())
                .unwrap_or(-1)
        });
        let accept_ranges = resp
            .headers()
            .get("accept-ranges")
            .and_then(|v| v.to_str().ok())
            .map(|s| s.to_ascii_lowercase().contains("bytes"))
            .unwrap_or(false);
        let ct = resolve_mime(
            resp.headers().get("content-type").and_then(|v| v.to_str().ok()),
            &final_url,
        );
        return Some(ResolvedTarget {
            original_url: original_url.to_string(),
            resolved_url: final_url,
            content_length: len,
            content_type: ct,
            supports_ranges: (status == 206 || accept_ranges) && len > 0,
            resolved_at: Instant::now(),
        });
    }
    None
}

fn resolve_target(st: &ProxyState, original_url: &str, force_refresh: bool) -> Result<ResolvedTarget, String> {
    if !force_refresh {
        if let Ok(guard) = st.targets.lock() {
            if let Some(cached) = guard.get(original_url) {
                if cached.resolved_at.elapsed() < TARGET_TTL {
                    return Ok(cached.clone());
                }
            }
        }
    }

    let waiter: Arc<(Mutex<Option<Result<ResolvedTarget, String>>>, Condvar)> = {
        let mut inflight = st.inflight_targets.lock().unwrap();
        if let Some(existing) = inflight.get(original_url) {
            let pair = existing.clone();
            drop(inflight);
            let mut lock = pair.0.lock().unwrap();
            while lock.is_none() {
                lock = pair.1.wait(lock).unwrap();
            }
            return lock.clone().unwrap();
        }
        let pair = Arc::new((Mutex::new(None), Condvar::new()));
        inflight.insert(original_url.to_string(), pair.clone());
        pair
    };

    let result = if let Some(primary) = probe_single(st, original_url, original_url) {
        if primary.content_length > 0 {
            Ok(primary)
        } else if let Some(fb) = canonical_archive_download(original_url)
            .and_then(|u| probe_single(st, original_url, &u))
        {
            Ok(fb)
        } else {
            Ok(primary)
        }
    } else if let Some(fb) =
        canonical_archive_download(original_url).and_then(|u| probe_single(st, original_url, &u))
    {
        Ok(fb)
    } else {
        Err("Upstream probe failed".to_string())
    };

    if let Ok(ref resolved) = result {
        if let Ok(mut guard) = st.targets.lock() {
            guard.insert(original_url.to_string(), resolved.clone());
        }
    }

    {
        let mut inflight = st.inflight_targets.lock().unwrap();
        inflight.remove(original_url);
    }
    {
        let mut lock = waiter.0.lock().unwrap();
        *lock = Some(result.clone());
        waiter.1.notify_all();
    }
    result
}

fn fetch_chunk(st: &Arc<ProxyState>, target: &ResolvedTarget, chunk_idx: u64) -> Option<Arc<Vec<u8>>> {
    let key = ChunkKey {
        url: target.resolved_url.clone(),
        idx: chunk_idx,
    };
    if let Ok(mut cache) = st.chunks.lock() {
        if let Some(hit) = cache.get(&key) {
            st.cache_hits.fetch_add(1, Ordering::Relaxed);
            return Some(hit);
        }
    }

    let chunk_start = (chunk_idx as i64) * (CHUNK_SIZE as i64);
    if target.content_length <= 0 || chunk_start >= target.content_length {
        return Some(Arc::new(Vec::new()));
    }
    let chunk_end = (target.content_length - 1).min(chunk_start + (CHUNK_SIZE as i64) - 1);

    let mut active = target.clone();
    for attempt in 0..2 {
        let range_hdr = format!("bytes={}-{}", chunk_start, chunk_end);
        let resp_res = st
            .agent
            .get(&active.resolved_url)
            .header("Range", &range_hdr)
            .header("User-Agent", "VaultIndex/2.4")
            .call();
        match resp_res {
            Ok(resp) => {
                let status = resp.status().as_u16();
                if (200..300).contains(&status) {
                    let mut buf = Vec::with_capacity((chunk_end - chunk_start + 1) as usize);
                    if resp.into_body().into_reader().read_to_end(&mut buf).is_ok() && !buf.is_empty() {
                        st.bytes_fetched.fetch_add(buf.len() as u64, Ordering::Relaxed);
                        let arc = Arc::new(buf);
                        if let Ok(mut cache) = st.chunks.lock() {
                            cache.put(
                                ChunkKey {
                                    url: active.resolved_url.clone(),
                                    idx: chunk_idx,
                                },
                                arc.clone(),
                            );
                        }
                        return Some(arc);
                    }
                } else if attempt == 0 && (status == 403 || status == 404 || status == 410 || status >= 500) {
                    if let Ok(refreshed) = resolve_target(st, &active.original_url, true) {
                        active = refreshed;
                        continue;
                    }
                }
            }
            Err(_) if attempt == 0 => {
                if let Ok(refreshed) = resolve_target(st, &active.original_url, true) {
                    active = refreshed;
                    continue;
                }
            }
            Err(_) => {}
        }
    }
    None
}

fn schedule_read_ahead(st: &Arc<ProxyState>, target: &ResolvedTarget, from_idx: u64) {
    if target.content_length <= 0 {
        return;
    }
    let max_idx = ((target.content_length - 1) as u64) / (CHUNK_SIZE as u64);
    for ahead in 1..=READ_AHEAD_CHUNKS {
        let idx = from_idx + ahead;
        if idx > max_idx {
            break;
        }
        let key = ChunkKey {
            url: target.resolved_url.clone(),
            idx,
        };
        let already_cached = st
            .chunks
            .lock()
            .map(|c| c.map.contains_key(&key))
            .unwrap_or(false);
        if already_cached {
            continue;
        }
        let inserted = st
            .inflight_chunks
            .lock()
            .map(|mut inf| inf.insert(key.clone()))
            .unwrap_or(false);
        if inserted {
            let st2 = st.clone();
            let t2 = target.clone();
            thread::spawn(move || {
                let _ = fetch_chunk(&st2, &t2, idx);
                if let Ok(mut inf) = st2.inflight_chunks.lock() {
                    inf.remove(&key);
                }
            });
        }
    }
}

fn percent_decode(s: &str) -> String {
    let bytes = s.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len() {
            if let Ok(hex) = std::str::from_utf8(&bytes[i + 1..i + 3]) {
                if let Ok(val) = u8::from_str_radix(hex, 16) {
                    out.push(val);
                    i += 3;
                    continue;
                }
            }
        } else if bytes[i] == b'+' {
            out.push(b' ');
            i += 1;
            continue;
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).to_string()
}

fn write_simple_response(sock: &mut TcpStream, status: &str, ct: &str, body: &[u8]) {
    let hdr = format!(
        "HTTP/1.1 {}\r\nContent-Type: {}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
        status,
        ct,
        body.len()
    );
    let _ = sock.write_all(hdr.as_bytes());
    let _ = sock.write_all(body);
    let _ = sock.flush();
}

fn handle_client(st: &Arc<ProxyState>, mut sock: TcpStream) -> std::io::Result<()> {
    sock.set_nodelay(true)?;
    sock.set_read_timeout(Some(Duration::from_secs(30)))?;
    sock.set_write_timeout(Some(Duration::from_secs(30)))?;

    let mut reader = BufReader::new(sock.try_clone()?);
    let mut first_line = String::new();
    if reader.read_line(&mut first_line)? == 0 {
        return Ok(());
    }
    let parts: Vec<&str> = first_line.trim().split_whitespace().collect();
    if parts.len() < 2 {
        return Ok(());
    }
    let method = parts[0].to_ascii_uppercase();
    let path_and_query = parts[1];

    let mut range_hdr: Option<String> = None;
    loop {
        let mut line = String::new();
        if reader.read_line(&mut line)? == 0 {
            break;
        }
        let t = line.trim();
        if t.is_empty() {
            break;
        }
        if t.len() >= 6 && t[..6].eq_ignore_ascii_case("range:") {
            range_hdr = Some(t[6..].trim().to_string());
        }
    }

    if let Some(rest) = path_and_query.strip_prefix("/playlist/") {
        let slug = rest.split(".m3u8").next().unwrap_or(rest).split('?').next().unwrap_or("");
        let found = st.playlists.lock().ok().and_then(|g| g.get(slug).cloned());
        match found {
            Some(m3u8) => write_simple_response(
                &mut sock,
                "200 OK",
                "application/vnd.apple.mpegurl; charset=utf-8",
                m3u8.as_bytes(),
            ),
            None => write_simple_response(&mut sock, "404 Not Found", "text/plain", b"Playlist not found"),
        }
        return Ok(());
    }

    if !path_and_query.starts_with("/stream") {
        write_simple_response(&mut sock, "404 Not Found", "text/plain", b"Not found");
        return Ok(());
    }

    let query = path_and_query.split_once('?').map(|(_, q)| q).unwrap_or("");
    let encoded_u = query
        .split('&')
        .find_map(|p| p.strip_prefix("u="))
        .unwrap_or("");
    let remote_url = percent_decode(encoded_u);
    if !remote_url.starts_with("http://") && !remote_url.starts_with("https://") {
        write_simple_response(&mut sock, "400 Bad Request", "text/plain", b"Invalid url");
        return Ok(());
    }

    let target = match resolve_target(st, &remote_url, false) {
        Ok(t) => t,
        Err(_) => {
            write_simple_response(&mut sock, "502 Bad Gateway", "text/plain", b"Stream unavailable");
            return Ok(());
        }
    };

    if !target.supports_ranges || target.content_length <= 0 {
        let resp = st
            .agent
            .get(&target.resolved_url)
            .header("User-Agent", "VaultIndex/2.4")
            .call();
        match resp {
            Ok(r) if (200..300).contains(&r.status().as_u16()) => {
                let mut hdr = format!(
                    "HTTP/1.1 200 OK\r\nContent-Type: {}\r\nConnection: close\r\n",
                    target.content_type
                );
                if target.content_length > 0 {
                    hdr.push_str(&format!("Content-Length: {}\r\n", target.content_length));
                }
                hdr.push_str("\r\n");
                sock.write_all(hdr.as_bytes())?;
                if method != "HEAD" {
                    let mut body_reader = r.into_body().into_reader();
                    let mut buf = [0u8; 32768];
                    loop {
                        let n = body_reader.read(&mut buf)?;
                        if n == 0 {
                            break;
                        }
                        sock.write_all(&buf[..n])?;
                    }
                }
                sock.flush()?;
            }
            _ => {
                write_simple_response(&mut sock, "502 Bad Gateway", "text/plain", b"Stream unavailable");
            }
        }
        return Ok(());
    }

    let total = target.content_length as u64;
    let parsed_range = range_hdr.as_deref().and_then(|hdr| {
        let spec = hdr
            .strip_prefix("bytes=")
            .or_else(|| hdr.strip_prefix("BYTES="))?
            .split(',')
            .next()?
            .trim();
        let (s_part, e_part) = spec.split_once('-')?;
        if s_part.is_empty() {
            let suffix = e_part.parse::<u64>().ok()?;
            let s = total.saturating_sub(suffix);
            Some((s, total - 1))
        } else {
            let s = s_part.parse::<u64>().ok()?;
            let e = if e_part.is_empty() {
                total - 1
            } else {
                e_part.parse::<u64>().ok()?.min(total - 1)
            };
            Some((s, e))
        }
    });

    let is_partial = parsed_range.is_some();
    let (start, end) = parsed_range.unwrap_or((0, total - 1));
    if start > end || end >= total {
        let hdr = format!(
            "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */{}\r\nConnection: close\r\n\r\n",
            total
        );
        sock.write_all(hdr.as_bytes())?;
        sock.flush()?;
        return Ok(());
    }

    let content_len = end - start + 1;
    let status_line = if is_partial { "206 Partial Content" } else { "200 OK" };
    let mut hdr = format!(
        "HTTP/1.1 {}\r\nContent-Type: {}\r\nAccept-Ranges: bytes\r\nContent-Length: {}\r\n",
        status_line, target.content_type, content_len
    );
    if is_partial {
        hdr.push_str(&format!("Content-Range: bytes {}-{}/{}\r\n", start, end, total));
    }
    hdr.push_str("Connection: close\r\n\r\n");
    sock.write_all(hdr.as_bytes())?;
    sock.flush()?;

    if method == "HEAD" {
        return Ok(());
    }

    let is_small_probe = is_partial && content_len <= 64 * 1024;
    let mut cursor = start;
    while cursor <= end {
        let chunk_idx = cursor / (CHUNK_SIZE as u64);
        let chunk_offset = (cursor % (CHUNK_SIZE as u64)) as usize;
        if !is_small_probe {
            schedule_read_ahead(st, &target, chunk_idx);
        }
        let chunk = match fetch_chunk(st, &target, chunk_idx) {
            Some(c) if c.len() > chunk_offset => c,
            _ => break,
        };
        let avail = chunk.len() - chunk_offset;
        let to_write = avail.min((end - cursor + 1) as usize);
        sock.write_all(&chunk[chunk_offset..chunk_offset + to_write])?;
        cursor += to_write as u64;
    }
    sock.flush()?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn canonical_fallback_rewrites_node_urls() {
        assert_eq!(
            canonical_archive_download("https://dn801208.us.archive.org/0/items/demo/song%201.mkv"),
            Some("https://archive.org/download/demo/song%201.mkv".to_string())
        );
        assert_eq!(
            canonical_archive_download("https://archive.org/download/demo/song.mkv"),
            None
        );
    }

    #[test]
    fn range_proxy_serves_206_and_caches() {
        let payload: Vec<u8> = (0..1_200_000usize).map(|i| ((i * 31) & 0xFF) as u8).collect();
        let up = TcpListener::bind("127.0.0.1:0").unwrap();
        let up_port = up.local_addr().unwrap().port();
        let data = Arc::new(payload.clone());
        thread::spawn(move || {
            for s in up.incoming().flatten() {
                let d = data.clone();
                thread::spawn(move || {
                    let mut sock = s;
                    let mut br = BufReader::new(sock.try_clone().unwrap());
                    let mut first = String::new();
                    if br.read_line(&mut first).unwrap_or(0) == 0 {
                        return;
                    }
                    let method = first.split_whitespace().next().unwrap_or("GET").to_string();
                    let mut range = None;
                    loop {
                        let mut l = String::new();
                        if br.read_line(&mut l).unwrap_or(0) == 0 || l.trim().is_empty() {
                            break;
                        }
                        if l.len() >= 6 && l[..6].eq_ignore_ascii_case("range:") {
                            range = Some(l[6..].trim().to_string());
                        }
                    }
                    if let Some(r) = range.and_then(|s| s.strip_prefix("bytes=").map(|x| x.to_string())) {
                        let (a, b) = r.split_once('-').unwrap();
                        let s_idx = a.parse::<usize>().unwrap();
                        let e_idx = if b.is_empty() { d.len() - 1 } else { b.parse::<usize>().unwrap().min(d.len() - 1) };
                        let len = e_idx - s_idx + 1;
                        let hdr = format!(
                            "HTTP/1.1 206 Partial Content\r\nContent-Type: video/x-matroska\r\nAccept-Ranges: bytes\r\nContent-Range: bytes {}-{}/{}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
                            s_idx, e_idx, d.len(), len
                        );
                        let _ = sock.write_all(hdr.as_bytes());
                        if method != "HEAD" {
                            let _ = sock.write_all(&d[s_idx..=e_idx]);
                        }
                    } else {
                        let hdr = format!(
                            "HTTP/1.1 200 OK\r\nContent-Type: video/x-matroska\r\nAccept-Ranges: bytes\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
                            d.len()
                        );
                        let _ = sock.write_all(hdr.as_bytes());
                        if method != "HEAD" {
                            let _ = sock.write_all(&d);
                        }
                    }
                });
            }
        });

        let proxy_port = ensure_started();
        assert!(proxy_port > 0);
        let remote = format!("http://127.0.0.1:{}/song.mkv", up_port);
        let proxied_url = format!(
            "http://127.0.0.1:{}/stream/song.mkv?u={}",
            proxy_port,
            remote.replace(':', "%3A").replace('/', "%2F")
        );

        let agent = ureq::Agent::new_with_defaults();
        let mut buf1 = Vec::new();
        agent
            .get(&proxied_url)
            .header("Range", "bytes=500000-749999")
            .call()
            .unwrap()
            .into_body()
            .into_reader()
            .read_to_end(&mut buf1)
            .unwrap();
        assert_eq!(buf1, payload[500_000..750_000]);

        let hits_before = stats().0;
        let mut buf2 = Vec::new();
        agent
            .get(&proxied_url)
            .header("Range", "bytes=600000-610000")
            .call()
            .unwrap()
            .into_body()
            .into_reader()
            .read_to_end(&mut buf2)
            .unwrap();
        assert_eq!(buf2, payload[600_000..=610_000]);
        assert!(stats().0 > hits_before);
    }
}
