use crate::models::{DeviceRecord, DeviceStatus};
use std::collections::{HashMap, HashSet};
use std::net::{IpAddr, Ipv4Addr, SocketAddr};
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};
use tokio::net::TcpStream;
use tokio::process::Command;
use tokio::time::timeout;

pub fn now_ms() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as u64)
        .unwrap_or(0)
}

pub fn find_adb_binary() -> String {
    if let Ok(p) = std::env::var("ADB") {
        if !p.is_empty() && Path::new(&p).exists() {
            return p;
        }
    }
    let home = std::env::var("HOME").unwrap_or_default();
    let mut candidates = vec![
        "/opt/homebrew/share/android-commandlinetools/platform-tools/adb".to_string(),
        "/opt/homebrew/bin/adb".to_string(),
        "/usr/local/bin/adb".to_string(),
        "/usr/bin/adb".to_string(),
    ];
    if !home.is_empty() {
        candidates.push(format!("{home}/Library/Android/sdk/platform-tools/adb"));
        candidates.push(format!("{home}/Android/Sdk/platform-tools/adb"));
    }
    if cfg!(windows) {
        if let Ok(local) = std::env::var("LOCALAPPDATA") {
            candidates.insert(0, format!("{local}\\Android\\Sdk\\platform-tools\\adb.exe"));
        }
    }
    for c in candidates {
        if Path::new(&c).exists() {
            return c;
        }
    }
    "adb".to_string()
}

pub fn adb_port() -> String {
    std::env::var("ADB_PORT").unwrap_or_else(|_| "5038".to_string())
}

pub async fn run_adb(adb_bin: &str, args: &[&str], timeout_secs: u64) -> Result<String, String> {
    let port = adb_port();
    let mut full_args = Vec::with_capacity(args.len() + 2);
    full_args.push("-P");
    full_args.push(&port);
    full_args.extend_from_slice(args);

    let mut cmd = Command::new(adb_bin);
    cmd.args(&full_args)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped());

    let child = cmd.spawn().map_err(|e| format!("Failed spawning adb: {e}"))?;
    let output = timeout(Duration::from_secs(timeout_secs), child.wait_with_output())
        .await
        .map_err(|_| "adb command timed out".to_string())?
        .map_err(|e| format!("adb wait failed: {e}"))?;

    let stdout = String::from_utf8_lossy(&output.stdout).to_string();
    let stderr = String::from_utf8_lossy(&output.stderr).to_string();
    if output.status.success() {
        Ok(stdout)
    } else if !stdout.is_empty() {
        Ok(format!("{stdout}\n{stderr}"))
    } else {
        Err(if stderr.trim().is_empty() {
            "adb exited with error".to_string()
        } else {
            stderr.trim().to_string()
        })
    }
}

pub async fn run_adb_bytes(adb_bin: &str, args: &[&str], timeout_secs: u64) -> Result<Vec<u8>, String> {
    let port = adb_port();
    let mut full_args = Vec::with_capacity(args.len() + 2);
    full_args.push("-P");
    full_args.push(&port);
    full_args.extend_from_slice(args);

    let mut cmd = Command::new(adb_bin);
    cmd.args(&full_args)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped());

    let child = cmd.spawn().map_err(|e| format!("Failed spawning adb: {e}"))?;
    let output = timeout(Duration::from_secs(timeout_secs), child.wait_with_output())
        .await
        .map_err(|_| "adb command timed out".to_string())?
        .map_err(|e| format!("adb wait failed: {e}"))?;

    if output.status.success() && !output.stdout.is_empty() {
        Ok(output.stdout)
    } else {
        let stderr = String::from_utf8_lossy(&output.stderr).trim().to_string();
        Err(if stderr.is_empty() { "No binary output returned".to_string() } else { stderr })
    }
}

/// Returns local physical LAN IPv4 addresses (e.g., 192.168.0.7) and /24 prefixes (e.g., "192.168.0").
pub async fn detect_lan_subnets() -> (Vec<String>, Vec<String>) {
    let mut ips: Vec<Ipv4Addr> = Vec::new();
    let mut prefixes: Vec<String> = Vec::new();

    if cfg!(windows) {
        if let Ok(out) = Command::new("ipconfig").output().await {
            let txt = String::from_utf8_lossy(&out.stdout);
            for line in txt.lines() {
                if line.contains("IPv4") {
                    if let Some(ip_str) = line.split(':').nth(1) {
                        if let Ok(ip) = ip_str.trim().parse::<Ipv4Addr>() {
                            if is_private_lan_v4(ip) && !ips.contains(&ip) {
                                ips.push(ip);
                            }
                        }
                    }
                }
            }
        }
    } else if let Ok(out) = Command::new("ifconfig").output().await {
        let txt = String::from_utf8_lossy(&out.stdout);
        let mut cur_iface = String::new();
        for line in txt.lines() {
            if !line.starts_with('\t') && !line.starts_with(' ') && line.contains(':') {
                cur_iface = line.split(':').next().unwrap_or("").to_string();
                continue;
            }
            // Ignore virtual / VPN tunnel interfaces when sweeping physical home LAN
            if cur_iface.starts_with("utun")
                || cur_iface.starts_with("tun")
                || cur_iface.starts_with("tap")
                || cur_iface.starts_with("awdl")
                || cur_iface.starts_with("llw")
                || cur_iface.starts_with("lo")
            {
                continue;
            }
            let trimmed = line.trim();
            if let Some(rest) = trimmed.strip_prefix("inet ") {
                if let Some(ip_token) = rest.split_whitespace().next() {
                    if let Ok(ip) = ip_token.parse::<Ipv4Addr>() {
                        if is_private_lan_v4(ip) && !ips.contains(&ip) {
                            ips.push(ip);
                        }
                    }
                }
            }
        }
    }

    for ip in &ips {
        let o = ip.octets();
        let prefix = format!("{}.{}.{}", o[0], o[1], o[2]);
        if !prefixes.contains(&prefix) {
            prefixes.push(prefix);
        }
    }

    let ip_strings = ips.into_iter().map(|i| i.to_string()).collect();
    (ip_strings, prefixes)
}

fn is_private_lan_v4(ip: Ipv4Addr) -> bool {
    let o = ip.octets();
    (o[0] == 192 && o[1] == 168)
        || (o[0] == 10 && o[1] != 42)
        || (o[0] == 172 && (16..=31).contains(&o[1]))
}

async fn read_arp_ips() -> Vec<String> {
    let mut out_ips = Vec::new();
    if let Ok(out) = Command::new("arp").arg("-a").output().await {
        let txt = String::from_utf8_lossy(&out.stdout);
        for line in txt.lines() {
            if line.contains("incomplete") {
                continue;
            }
            if let (Some(s), Some(e)) = (line.find('('), line.find(')')) {
                if e > s + 1 {
                    let ip_str = &line[s + 1..e];
                    if let Ok(ip) = ip_str.parse::<Ipv4Addr>() {
                        if is_private_lan_v4(ip) {
                            out_ips.push(ip.to_string());
                        }
                    }
                }
            }
        }
    }
    out_ips
}

#[derive(Debug, Clone)]
pub struct RawAdbDevice {
    pub target: String,
    pub state: String, // "device", "unauthorized", "offline"
    pub model_hint: String,
    pub device_hint: String,
}

pub fn parse_adb_devices(output: &str) -> Vec<RawAdbDevice> {
    let mut out = Vec::new();
    for line in output.lines() {
        let line = line.trim();
        if line.is_empty() || line.starts_with("List of devices") || line.starts_with('*') {
            continue;
        }
        let mut parts = line.split_whitespace();
        let target = match parts.next() {
            Some(t) => t.to_string(),
            None => continue,
        };
        let state = match parts.next() {
            Some(s) => s.to_string(),
            None => continue,
        };
        let mut model_hint = String::new();
        let mut device_hint = String::new();
        for tok in parts {
            if let Some(m) = tok.strip_prefix("model:") {
                model_hint = m.replace('_', " ");
            } else if let Some(d) = tok.strip_prefix("device:") {
                device_hint = d.to_string();
            }
        }
        out.push(RawAdbDevice {
            target,
            state,
            model_hint,
            device_hint,
        });
    }
    out
}

pub fn split_target_host_port(target: &str) -> (String, u16) {
    if let Some((h, p)) = target.rsplit_once(':') {
        if let Ok(port) = p.parse::<u16>() {
            return (h.to_string(), port);
        }
    }
    (target.to_string(), 5555)
}

pub fn infer_friendly_name_and_kind(
    manufacturer: &str,
    model: &str,
    brand: &str,
    device: &str,
    fallback_hint: &str,
) -> (String, String) {
    let hay = format!("{manufacturer} {model} {brand} {device} {fallback_hint}").to_lowercase();
    let kind = if hay.contains("aft") || hay.contains("fire") || hay.contains("stick") || hay.contains("chromecast") || hay.contains("sabrina") || hay.contains("boreal") || hay.contains("leap") || hay.contains("realme") {
        if hay.contains("jio") || hay.contains("stb") || hay.contains("jhsc") {
            "stb".to_string()
        } else {
            "stick".to_string()
        }
    } else if hay.contains("jio") || hay.contains("stb") || hay.contains("jhsc") || hay.contains("skyworth") {
        "stb".to_string()
    } else if hay.contains("tv") || hay.contains("bravia") || hay.contains("shield") {
        "tv".to_string()
    } else if hay.contains("pad") || hay.contains("tab") {
        "tablet".to_string()
    } else {
        "tv".to_string()
    };

    let friendly = if hay.contains("aftsss") {
        "Amazon Fire TV Stick".to_string()
    } else if hay.contains("aftmm") || hay.contains("aftka") || hay.contains("aftk") {
        "Amazon Fire TV Stick 4K".to_string()
    } else if hay.contains("jio") || hay.contains("jhsc") || hay.contains("ril") {
        if model.is_empty() {
            "JioTV Set-Top Box".to_string()
        } else {
            format!("JioTV STB ({model})")
        }
    } else if hay.contains("realme") || hay.contains("rmx") || hay.contains("leap") {
        if model.is_empty() {
            "Realme 4K TV Stick".to_string()
        } else {
            format!("Realme 4K TV ({model})")
        }
    } else if hay.contains("chromecast") || hay.contains("sabrina") || hay.contains("boreal") {
        "Google TV / Chromecast 4K".to_string()
    } else if !model.is_empty() && !manufacturer.is_empty() {
        if model.to_lowercase().contains(&manufacturer.to_lowercase()) {
            model.to_string()
        } else {
            format!("{manufacturer} {model}")
        }
    } else if !model.is_empty() {
        model.to_string()
    } else if !fallback_hint.is_empty() {
        fallback_hint.to_string()
    } else {
        "Android TV Device".to_string()
    };

    (friendly, kind)
}

pub async fn scan_and_reconcile<F>(
    adb_bin: &str,
    existing: Vec<DeviceRecord>,
    mut on_progress: F,
) -> (Vec<DeviceRecord>, u64)
where
    F: FnMut(String, usize) + Send,
{
    let started = Instant::now();
    let (local_ips, prefixes) = detect_lan_subnets().await;
    let arp_ips = read_arp_ips().await;

    on_progress("Sweeping LAN & saved endpoints…".to_string(), 0);

    // 1. Collect candidate host:port targets: saved endpoints + port 5555 across local /24 + ARP
    let mut candidate_ports: HashSet<(String, u16)> = HashSet::new();
    let mut local_ip_set: HashSet<String> = HashSet::new();
    for ip in &local_ips {
        local_ip_set.insert(ip.clone());
    }

    for dev in &existing {
        if dev.ip.parse::<IpAddr>().is_ok() {
            candidate_ports.insert((dev.ip.clone(), if dev.port == 0 { 5555 } else { dev.port }));
        }
    }
    for ip in arp_ips {
        if !local_ip_set.contains(&ip) {
            candidate_ports.insert((ip, 5555));
        }
    }
    for prefix in &prefixes {
        for host in 1..=254u8 {
            let ip = format!("{prefix}.{host}");
            if !local_ip_set.contains(&ip) {
                candidate_ports.insert((ip, 5555));
            }
        }
    }

    // 2. Concurrent TCP probe (~300ms total across 254 IPs!)
    let mut handles = Vec::with_capacity(candidate_ports.len());
    for (ip, port) in candidate_ports {
        handles.push(tokio::spawn(async move {
            let addr_str = format!("{ip}:{port}");
            if let Ok(sock) = addr_str.parse::<SocketAddr>() {
                if timeout(Duration::from_millis(320), TcpStream::connect(sock))
                    .await
                    .map(|r| r.is_ok())
                    .unwrap_or(false)
                {
                    return Some((ip, port));
                }
            }
            None
        }));
    }

    let mut open_endpoints: Vec<(String, u16)> = Vec::new();
    for h in handles {
        if let Ok(Some(ep)) = h.await {
            open_endpoints.push(ep);
        }
    }

    on_progress(
        format!("Probing {} open ADB ports…", open_endpoints.len()),
        open_endpoints.len(),
    );

    // 3. Ensure ADB knows each open endpoint (parallel adb connect with 2s cap)
    let current_raw = run_adb(adb_bin, &["devices", "-l"], 5)
        .await
        .unwrap_or_default();
    let current_targets: HashSet<String> = parse_adb_devices(&current_raw)
        .into_iter()
        .filter(|d| d.state == "device")
        .map(|d| d.target)
        .collect();

    let mut connect_handles = Vec::new();
    for (ip, port) in &open_endpoints {
        let ep = format!("{ip}:{port}");
        if !current_targets.contains(&ep) {
            let adb_owned = adb_bin.to_string();
            connect_handles.push(tokio::spawn(async move {
                let _ = run_adb(&adb_owned, &["connect", &ep], 2).await;
            }));
        }
    }
    for h in connect_handles {
        let _ = h.await;
    }

    // 4. Read refreshed `adb devices -l`
    let refreshed_raw = run_adb(adb_bin, &["devices", "-l"], 5)
        .await
        .unwrap_or_default();
    let live_devices = parse_adb_devices(&refreshed_raw);

    // Also prune stale ADB ghost entries whose TCP port is no longer open
    for d in &live_devices {
        if d.state == "offline" {
            let _ = run_adb(adb_bin, &["disconnect", &d.target], 2).await;
        }
    }

    let now = now_ms();
    let mut by_serial: HashMap<String, DeviceRecord> = HashMap::new();
    let mut by_ip: HashMap<String, String> = HashMap::new();
    for mut dev in existing {
        dev.status = DeviceStatus::Offline;
        by_ip.insert(dev.ip.clone(), dev.serial.clone());
        by_serial.insert(dev.serial.clone(), dev);
    }

    // 5. Fetch quick identity properties in parallel for all online/unauthorized ADB devices
    let mut probe_tasks = Vec::new();
    for raw in live_devices {
        if raw.state == "offline" {
            continue;
        }
        let adb_owned = adb_bin.to_string();
        probe_tasks.push(tokio::spawn(async move {
            let (ip, port) = split_target_host_port(&raw.target);
            if raw.state == "unauthorized" {
                return (raw, ip, port, None);
            }
            let cmd = "getprop ro.serialno; echo '---'; getprop ro.product.manufacturer; echo '---'; getprop ro.product.model; echo '---'; getprop ro.product.brand; echo '---'; getprop ro.product.device";
            let res = run_adb(&adb_owned, &["-s", &raw.target, "shell", cmd], 3)
                .await
                .ok();
            (raw, ip, port, res)
        }));
    }

    for task in probe_tasks {
        let Ok((raw, ip, port, props_res)) = task.await else {
            continue;
        };

        let (mut serial, mut mfg, mut model, mut brand, mut device_code) = (
            String::new(),
            String::new(),
            raw.model_hint.clone(),
            String::new(),
            raw.device_hint.clone(),
        );

        if let Some(txt) = props_res {
            let parts: Vec<&str> = txt.split("---").collect();
            if parts.len() >= 5 {
                serial = parts[0].trim().to_string();
                mfg = parts[1].trim().to_string();
                let m = parts[2].trim();
                if !m.is_empty() {
                    model = m.to_string();
                }
                brand = parts[3].trim().to_string();
                let dc = parts[4].trim();
                if !dc.is_empty() {
                    device_code = dc.to_string();
                }
            }
        }

        // Reconcile identity: prefer hardware ro.serialno -> match existing IP -> fallback target
        let resolved_serial = if !serial.is_empty() && serial != "unknown" {
            serial
        } else if let Some(prev_ser) = by_ip.get(&ip) {
            prev_ser.clone()
        } else if raw.target.contains(':') {
            format!("net_{ip}_{port}")
        } else {
            raw.target.clone()
        };

        let status = if raw.state == "device" {
            DeviceStatus::Online
        } else {
            DeviceStatus::Unauthorized
        };

        let (friendly, kind) =
            infer_friendly_name_and_kind(&mfg, &model, &brand, &device_code, &raw.model_hint);

        if let Some(prev) = by_serial.get_mut(&resolved_serial) {
            prev.adb_target = raw.target;
            prev.ip = ip;
            prev.port = port;
            prev.status = status;
            prev.last_seen_ms = now;
            if !mfg.is_empty() {
                prev.manufacturer = mfg;
            }
            if !model.is_empty() {
                prev.model = model;
            }
            if !brand.is_empty() {
                prev.brand = brand;
            }
            if prev.friendly_name.starts_with("Android TV") || prev.friendly_name.is_empty() {
                prev.friendly_name = friendly;
            }
            if !kind.is_empty() {
                prev.device_kind = kind;
            }
        } else {
            by_serial.insert(
                resolved_serial.clone(),
                DeviceRecord {
                    id: resolved_serial.clone(),
                    serial: resolved_serial,
                    adb_target: raw.target,
                    ip,
                    port,
                    friendly_name: friendly,
                    custom_alias: None,
                    device_kind: kind,
                    manufacturer: mfg,
                    model,
                    brand,
                    status,
                    first_seen_ms: now,
                    last_seen_ms: now,
                    last_inspected_ms: 0,
                    specs: None,
                },
            );
        }
    }

    let mut result: Vec<DeviceRecord> = by_serial.into_values().collect();
    result.sort_by(|a, b| {
        let rank = |s: &DeviceStatus| match s {
            DeviceStatus::Online => 0,
            DeviceStatus::Unauthorized => 1,
            DeviceStatus::Offline => 2,
        };
        rank(&a.status)
            .cmp(&rank(&b.status))
            .then_with(|| b.last_seen_ms.cmp(&a.last_seen_ms))
            .then_with(|| a.friendly_name.cmp(&b.friendly_name))
    });

    (result, started.elapsed().as_millis() as u64)
}

pub fn load_registry(path: &PathBuf) -> Vec<DeviceRecord> {
    std::fs::read_to_string(path)
        .ok()
        .and_then(|s| serde_json::from_str::<Vec<DeviceRecord>>(&s).ok())
        .unwrap_or_default()
}

pub fn save_registry(path: &PathBuf, devices: &[DeviceRecord]) {
    if let Some(parent) = path.parent() {
        let _ = std::fs::create_dir_all(parent);
    }
    if let Ok(json) = serde_json::to_string_pretty(devices) {
        let tmp = path.with_extension("json.tmp");
        if std::fs::write(&tmp, &json).is_ok() {
            let _ = std::fs::rename(&tmp, path);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_adb_devices_list_cleanly() {
        let sample = "\
List of devices attached
* daemon not running; starting now at tcp:5038
192.168.0.9:5555       device product:JHSC200 model:JHSC200 device:JHSC200 transport_id:4
192.168.0.14:5555      unauthorized transport_id:7
192.168.0.22:5555      offline product:sabrina model:Chromecast device:sabrina

";
        let parsed = parse_adb_devices(sample);
        assert_eq!(parsed.len(), 3);
        assert_eq!(parsed[0].target, "192.168.0.9:5555");
        assert_eq!(parsed[0].state, "device");
        assert_eq!(parsed[0].model_hint, "JHSC200");
        assert_eq!(parsed[1].state, "unauthorized");
        assert_eq!(parsed[2].target, "192.168.0.22:5555");
        assert_eq!(parsed[2].device_hint, "sabrina");
    }

    #[test]
    fn infers_tv_stick_and_stb_friendly_names() {
        let (jio_name, jio_kind) = infer_friendly_name_and_kind("Skyworth", "JHSC200", "Jio", "JHSC200", "");
        assert_eq!(jio_kind, "stb");
        assert!(jio_name.contains("JioTV"));

        let (ftv_name, ftv_kind) = infer_friendly_name_and_kind("Amazon", "AFTMM", "Amazon", "mantis", "");
        assert_eq!(ftv_kind, "stick");
        assert_eq!(ftv_name, "Amazon Fire TV Stick 4K");

        let (cc_name, cc_kind) = infer_friendly_name_and_kind("Google", "Chromecast", "google", "sabrina", "");
        assert_eq!(cc_kind, "stick");
        assert_eq!(cc_name, "Google TV / Chromecast 4K");
    }
}
