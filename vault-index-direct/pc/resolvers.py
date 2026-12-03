"""High-speed concurrent direct-host resolvers, page/folder link miners, and ranker."""

from __future__ import annotations

import base64
from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass, field
import html as html_lib
import http.cookiejar
import json
import math
import re
import ssl
import threading
import time
from typing import Any
import urllib.error
import urllib.parse
import urllib.request

from mediainfo_probe import format_bytes, probe_media_url

USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
)
UA_API = "VaultIndexDirect/1.0 (https://github.com/bhargavpa/Mediascraper; media-search)"

VIDEO_EXTS = {".mkv", ".mp4", ".m4v", ".webm", ".avi", ".mov", ".ts", ".m2ts", ".mpg", ".mpeg", ".ogv", ".flv"}
AUDIO_EXTS = {".flac", ".mp3", ".m4a", ".aac", ".ogg", ".opus", ".wav", ".alac", ".ac3", ".eac3", ".dts", ".wma"}
SUB_EXTS = {".srt", ".vtt", ".ass", ".ssa", ".sub"}
DOC_EXTS = {".pdf", ".epub", ".djvu", ".cbz", ".cbr", ".txt", ".mobi"}
SOFT_EXTS = {".iso", ".zip", ".7z", ".rar", ".tar", ".gz", ".dmg", ".exe", ".msi", ".apk", ".img"}
MEDIA_EXTS = VIDEO_EXTS | AUDIO_EXTS

HOST_RELIABILITY_SCORE = {
    "pixeldrain": 28.0,
    "archive": 26.0,
    "wikimedia": 26.0,
    "openverse": 25.0,
    "opendir": 24.0,
    "direct": 24.0,
    "gofile": 22.0,
    "onedrive": 21.0,
    "gdrive": 20.0,
    "mediafire": 18.0,
    "gdflix": 10.0,
}

URL_EXTRACT_RE = re.compile(r"https?://[^\s<>\"'\]\)]+", re.IGNORECASE)

# Public, no-config SearXNG instances used as a zero-key multi-host discovery
# fallback. These are queried with site:-scoped operators so a plain text query
# can surface Pixeldrain / Gofile / MediaFire / GDrive / OneDrive share links
# without the user configuring any Brave / Google / self-hosted SearXNG key.
# No account, cookie, API key, device ID, or local identifier is ever sent —
# only the (spoofed, generic) User-Agent and the search query text.
PUBLIC_SEARXNG_INSTANCES = (
    "https://searx.be",
    "https://search.inetol.net",
    "https://priv.au",
    "https://searx.tiekoetter.com",
    "https://search.rhscz.eu",
)

# Private / loopback / link-local ranges that the streaming proxy must never be
# tricked into fetching (SSRF guard). Checked against the resolved host.
_PRIVATE_IP_RE = re.compile(
    r"^(?:"
    r"127\.|"                       # loopback
    r"10\.|"                        # private class A
    r"169\.254\.|"                  # link-local
    r"192\.168\.|"                  # private class C
    r"172\.(?:1[6-9]|2\d|3[01])\.|" # private class B 172.16-31
    r"0\.|"                         # this-network
    r"::1|"                         # IPv6 loopback
    r"fc|fd|fe80"                   # IPv6 ULA / link-local
    r")",
    re.IGNORECASE,
)


def is_safe_public_url(url: str) -> bool:
    """SSRF guard: reject URLs that resolve to private / loopback / link-local
    hosts so the streaming proxy can only reach genuine public media hosts."""
    import socket as _socket

    try:
        parts = urllib.parse.urlsplit(url)
    except Exception:
        return False
    if parts.scheme not in ("http", "https"):
        return False
    host = parts.hostname or ""
    if not host:
        return False
    low = host.lower()
    if low in ("localhost", "localhost.localdomain") or low.endswith(".local"):
        return False
    # Literal IPs and hostnames that look like metadata endpoints
    if _PRIVATE_IP_RE.match(host) or host == "169.254.169.254":
        return False
    try:
        for res in _socket.getaddrinfo(host, None):
            ip = res[4][0]
            if _PRIVATE_IP_RE.match(ip) or ip == "169.254.169.254":
                return False
    except Exception:
        # If we cannot resolve it, be conservative and allow only well-formed
        # public-looking hosts (no resolution means we block to be safe).
        return False
    return True


@dataclass
class StreamEntry:
    id: str
    title: str
    filename: str
    host: str
    source_url: str
    direct_url: str
    size_bytes: int | None = None
    mime: str = ""
    media_type: str = "other"  # video | audio | other
    ext: str = ""
    status: str = "ready"  # ready | gated | error
    status_note: str = ""
    headers: dict[str, str] = field(default_factory=dict)
    badges: list[str] = field(default_factory=list)
    score: dict[str, float] = field(default_factory=dict)
    mediainfo: dict[str, Any] | None = None
    created_at: float = field(default_factory=time.time)


class TTLRegistry:
    """Thread-safe stream + search cache so proxy, downloads, and MediaInfo stay <5ms on repeat."""

    def __init__(self) -> None:
        self._lock = threading.Lock()
        self._streams: dict[str, StreamEntry] = {}
        self._search_cache: dict[str, tuple[float, dict[str, Any]]] = {}
        self._id_counter = 0

    def register(self, entry: StreamEntry) -> StreamEntry:
        with self._lock:
            key = f"{entry.host}|{entry.source_url}|{entry.direct_url}"
            for existing in self._streams.values():
                if f"{existing.host}|{existing.source_url}|{existing.direct_url}" == key:
                    if existing.mediainfo and not entry.mediainfo:
                        entry.mediainfo = existing.mediainfo
                    existing.direct_url = entry.direct_url or existing.direct_url
                    existing.size_bytes = entry.size_bytes or existing.size_bytes
                    existing.status = entry.status
                    existing.status_note = entry.status_note
                    existing.headers = entry.headers or existing.headers
                    existing.score = entry.score
                    return existing
            self._id_counter += 1
            entry.id = f"s{self._id_counter:05d}"
            self._streams[entry.id] = entry
            if len(self._streams) > 1500:
                oldest = sorted(self._streams.values(), key=lambda x: x.created_at)[:300]
                for item in oldest:
                    self._streams.pop(item.id, None)
            return entry

    def get(self, stream_id: str) -> StreamEntry | None:
        with self._lock:
            return self._streams.get(stream_id)

    def get_search(self, key: str, ttl_sec: float = 180.0) -> dict[str, Any] | None:
        with self._lock:
            hit = self._search_cache.get(key)
            if not hit:
                return None
            ts, payload = hit
            if time.time() - ts > ttl_sec:
                self._search_cache.pop(key, None)
                return None
            return payload

    def put_search(self, key: str, payload: dict[str, Any]) -> None:
        with self._lock:
            self._search_cache[key] = (time.time(), payload)
            if len(self._search_cache) > 64:
                oldest_k = min(self._search_cache, key=lambda k: self._search_cache[k][0])
                self._search_cache.pop(oldest_k, None)

    def stats(self) -> dict[str, int]:
        with self._lock:
            probed = sum(1 for s in self._streams.values() if s.mediainfo is not None)
            return {
                "streams_cached": len(self._streams),
                "searches_cached": len(self._search_cache),
                "mediainfo_cached": probed,
            }


REGISTRY = TTLRegistry()


def _make_ssl_ctx() -> ssl.SSLContext:
    return ssl.create_default_context()


def _http_request(
    url: str,
    *,
    method: str = "GET",
    headers: dict[str, str] | None = None,
    data: bytes | None = None,
    timeout: float = 10.0,
    max_bytes: int = 2_000_000,
    with_cookies: bool = False,
) -> tuple[int, str, dict[str, str], bytes, str]:
    jar = http.cookiejar.CookieJar() if with_cookies else None
    opener = (
        urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(jar),
            urllib.request.HTTPSHandler(context=_make_ssl_ctx()),
        )
        if jar is not None
        else urllib.request.build_opener(urllib.request.HTTPSHandler(context=_make_ssl_ctx()))
    )
    req_hdrs = {
        "User-Agent": USER_AGENT,
        "Accept": "text/html,application/xhtml+xml,application/json,*/*;q=0.8",
        "Accept-Language": "en-US,en;q=0.9",
    }
    if headers:
        req_hdrs.update(headers)
    req = urllib.request.Request(url, data=data, headers=req_hdrs, method=method)
    with opener.open(req, timeout=timeout) as resp:
        status = getattr(resp, "status", 200)
        final_url = resp.geturl()
        resp_hdrs = {k.lower(): v for k, v in resp.headers.items()}
        body = b"" if method == "HEAD" else resp.read(max_bytes)
        cookie_str = ""
        if jar:
            cookie_str = "; ".join(f"{c.name}={c.value}" for c in jar)
        return status, final_url, resp_hdrs, body, cookie_str


def _is_gated_html(text: str) -> bool:
    low = text[:8000].lower()
    markers = ("cf-turnstile", "just a moment...", "g-recaptcha", "h-captcha", "verify you are human", "challenge-platform")
    return any(m in low for m in markers)


def _guess_ext(name: str, url: str = "") -> str:
    for candidate in (name, url.split("?", 1)[0]):
        low = candidate.lower().strip()
        m = re.search(r"(\.[a-z0-9]{2,5})$", low)
        if m:
            return m.group(1)
    return ""


def _classify_media_type(ext: str, mime: str = "") -> str:
    m = (mime or "").lower()
    if ext in VIDEO_EXTS or m.startswith("video/"):
        return "video"
    if ext in AUDIO_EXTS or m.startswith("audio/"):
        return "audio"
    return "other"


def _extract_filename_from_cd(cd: str) -> str:
    if not cd:
        return ""
    m = re.search(r"filename\*=UTF-8''([^;]+)", cd, re.IGNORECASE)
    if m:
        return urllib.parse.unquote(m.group(1)).strip("\"' ")
    m2 = re.search(r'filename="?([^";]+)"?', cd, re.IGNORECASE)
    return m2.group(1).strip() if m2 else ""


def _infer_badges(text: str, ext: str) -> list[str]:
    low = text.lower()
    badges: list[str] = []
    checks = [
        ("2160p" in low or "4k" in low or "uhd" in low, "4K UHD"),
        ("1080p" in low, "1080p"),
        ("720p" in low, "720p"),
        ("remux" in low, "Remux"),
        ("truehd" in low, "TrueHD"),
        ("atmos" in low, "Atmos"),
        ("dts-hd" in low or "dtsma" in low, "DTS-HD"),
        ("dts" in low and "dts-hd" not in low, "DTS"),
        ("ddp" in low or "eac3" in low or "e-ac-3" in low or "dd+" in low, "DD+"),
        ("hdr" in low or "dolby vision" in low or ".dv." in low, "HDR/DV"),
        ("hevc" in low or "x265" in low or "h265" in low or "h.265" in low, "HEVC"),
        ("x264" in low or "h264" in low or "h.264" in low, "H.264"),
        ("24bit" in low or "24-bit" in low or "96khz" in low, "Hi-Res"),
        ("flac" in low or ext == ".flac", "FLAC"),
    ]
    for cond, label in checks:
        if cond and label not in badges:
            badges.append(label)
    if ext and ext.lstrip(".").upper() not in badges:
        badges.append(ext.lstrip(".").upper())
    return badges[:7]


def score_entry(entry: StreamEntry, query: str = "") -> dict[str, float]:
    hay = f"{entry.title} {entry.filename} {entry.ext}".lower()
    tokens = [t for t in re.split(r"[^a-z0-9]+", query.lower()) if len(t) >= 2]
    if tokens:
        matched = sum(1 for t in tokens if t in hay)
        phrase = 10.0 if query.lower().strip() in hay else 0.0
        match_pts = min(40.0, (matched / len(tokens)) * 32.0 + phrase)
    else:
        match_pts = 28.0

    quality_pts = 10.0
    if "4K UHD" in entry.badges:
        quality_pts += 12.0
    elif "1080p" in entry.badges:
        quality_pts += 9.0
    elif "720p" in entry.badges:
        quality_pts += 5.0
    if any(b in entry.badges for b in ("TrueHD", "Atmos", "DTS-HD", "FLAC", "Hi-Res")):
        quality_pts += 8.0
    elif any(b in entry.badges for b in ("DTS", "DD+", "HEVC")):
        quality_pts += 5.0
    if entry.ext in (".mkv", ".flac", ".mp4"):
        quality_pts += 2.0
    quality_pts = min(32.0, quality_pts)

    rel_pts = HOST_RELIABILITY_SCORE.get(entry.host, 15.0)
    if entry.status == "gated":
        rel_pts = 3.0
    elif entry.status == "error":
        rel_pts = 1.0
    if entry.size_bytes and entry.size_bytes > 5_000_000:
        rel_pts = min(28.0, rel_pts + min(4.0, math.log10(entry.size_bytes / 1_000_000.0 + 1.0) * 1.5))

    total = round(match_pts + quality_pts + rel_pts, 1)
    return {
        "total": total,
        "match": round(match_pts, 1),
        "quality": round(quality_pts, 1),
        "reliability": round(rel_pts, 1),
    }


def detect_host(url: str) -> str:
    low = url.lower()
    if "pixeldrain.com" in low:
        return "pixeldrain"
    if "drive.google.com" in low or "drive.usercontent.google.com" in low:
        return "gdrive"
    if "mediafire.com" in low:
        return "mediafire"
    if "1drv.ms" in low or "onedrive.live.com" in low or "sharepoint.com" in low:
        return "onedrive"
    if "gofile.io" in low:
        return "gofile"
    if "gdflix" in low:
        return "gdflix"
    if "archive.org" in low:
        return "archive"
    if "wikimedia.org" in low:
        return "wikimedia"
    return "direct"


# ---------------------------------------------------------------------------
# Individual Host Resolvers
# ---------------------------------------------------------------------------

def resolve_pixeldrain(url: str) -> list[StreamEntry]:
    m_list = re.search(r"pixeldrain\.com/l/([A-Za-z0-9_-]+)", url)
    if m_list:
        lid = m_list.group(1)
        _, _, _, body, _ = _http_request(f"https://pixeldrain.com/api/list/{lid}", timeout=8.0)
        data = json.loads(body.decode("utf-8", "ignore"))
        out: list[StreamEntry] = []
        for f in data.get("files", []):
            fid = f.get("id", "")
            name = f.get("name") or f"{fid}.bin"
            ext = _guess_ext(name)
            mime = f.get("mime_type", "")
            out.append(
                StreamEntry(
                    id="",
                    title=name,
                    filename=name,
                    host="pixeldrain",
                    source_url=f"https://pixeldrain.com/u/{fid}",
                    direct_url=f"https://pixeldrain.com/api/file/{fid}",
                    size_bytes=f.get("size"),
                    mime=mime,
                    media_type=_classify_media_type(ext, mime),
                    ext=ext,
                    badges=_infer_badges(name, ext),
                    status="ready" if f.get("can_download", True) else "gated",
                    status_note="" if f.get("can_download", True) else str(f.get("availability", "Limited")),
                )
            )
        return out

    m_file = re.search(r"pixeldrain\.com/(?:u|file|api/file)/([A-Za-z0-9_-]+)", url)
    if not m_file:
        return []
    fid = m_file.group(1)
    _, _, _, body, _ = _http_request(f"https://pixeldrain.com/api/file/{fid}/info", timeout=8.0)
    f = json.loads(body.decode("utf-8", "ignore"))
    name = f.get("name") or f"{fid}.bin"
    ext = _guess_ext(name)
    mime = f.get("mime_type", "")
    return [
        StreamEntry(
            id="",
            title=name,
            filename=name,
            host="pixeldrain",
            source_url=f"https://pixeldrain.com/u/{fid}",
            direct_url=f"https://pixeldrain.com/api/file/{fid}",
            size_bytes=f.get("size"),
            mime=mime,
            media_type=_classify_media_type(ext, mime),
            ext=ext,
            badges=_infer_badges(name, ext),
            status="ready" if f.get("can_download", True) else "gated",
            status_note="" if f.get("can_download", True) else str(f.get("availability", "Bandwidth limit")),
        )
    ]


def resolve_gdrive(url: str) -> list[StreamEntry]:
    m_folder = re.search(r"drive\.google\.com/drive/(?:u/\d+/)?folders/([A-Za-z0-9_-]+)", url)
    if m_folder:
        folder_id = m_folder.group(1)
        _, _, _, body, _ = _http_request(f"https://drive.google.com/drive/folders/{folder_id}", timeout=10.0)
        text = body.decode("utf-8", "ignore")
        entries: list[StreamEntry] = []
        seen_ids: set[str] = set()
        # Folder pages embed item tuples & data-id blocks cleanly
        for m in re.finditer(r'data-id="([A-Za-z0-9_-]{18,44})".{0,400}?data-tooltip="([^"]+)"', text, re.S):
            fid, name = m.group(1), html_lib.unescape(m.group(2)).strip()
            if fid == folder_id or fid in seen_ids:
                continue
            seen_ids.add(fid)
            ext = _guess_ext(name)
            entries.append(
                StreamEntry(
                    id="",
                    title=name,
                    filename=name,
                    host="gdrive",
                    source_url=f"https://drive.google.com/file/d/{fid}/view",
                    direct_url=f"https://drive.usercontent.google.com/download?id={fid}&export=download&confirm=t",
                    media_type=_classify_media_type(ext),
                    ext=ext,
                    badges=_infer_badges(name, ext),
                    status="ready",
                    status_note="Folder item (live download verified on play/probe)",
                )
            )
        if entries:
            return entries[:40]
        return [
            StreamEntry(
                id="",
                title=f"Google Drive Folder ({folder_id})",
                filename=folder_id,
                host="gdrive",
                source_url=url,
                direct_url=url,
                status="gated",
                status_note="Folder listing requires Drive login/API key or contained no public direct entries",
            )
        ]

    m_id = (
        re.search(r"drive\.google\.com/file/d/([A-Za-z0-9_-]+)", url)
        or re.search(r"[?&]id=([A-Za-z0-9_-]+)", url)
    )
    if not m_id:
        return []
    fid = m_id.group(1)
    dl_url = f"https://drive.google.com/uc?export=download&id={fid}"
    jar = http.cookiejar.CookieJar()
    opener = urllib.request.build_opener(
        urllib.request.HTTPCookieProcessor(jar),
        urllib.request.HTTPSHandler(context=_make_ssl_ctx()),
    )
    req = urllib.request.Request(dl_url, headers={"User-Agent": USER_AGENT, "Range": "bytes=0-1023"})
    with opener.open(req, timeout=10.0) as resp:
        hdrs = {k.lower(): v for k, v in resp.headers.items()}
        ct = hdrs.get("content-type", "").lower()
        final_u = resp.geturl()
        snippet = resp.read(32_768)

    if "text/html" not in ct:
        name = _extract_filename_from_cd(hdrs.get("content-disposition", "")) or f"gdrive-{fid}"
        ext = _guess_ext(name)
        sz = _parse_size_hdr(hdrs)
        cookie_str = "; ".join(f"{c.name}={c.value}" for c in jar)
        return [
            StreamEntry(
                id="",
                title=name,
                filename=name,
                host="gdrive",
                source_url=f"https://drive.google.com/file/d/{fid}/view",
                direct_url=final_u,
                size_bytes=sz,
                mime=ct.split(";")[0],
                media_type=_classify_media_type(ext, ct),
                ext=ext,
                headers={"Cookie": cookie_str} if cookie_str else {},
                badges=_infer_badges(name, ext),
                status="ready",
            )
        ]

    html_txt = snippet.decode("utf-8", "ignore")
    if "quota exceeded" in html_txt.lower() or "too many users" in html_txt.lower():
        return [
            StreamEntry(
                id="",
                title=f"Google Drive File ({fid})",
                filename=fid,
                host="gdrive",
                source_url=f"https://drive.google.com/file/d/{fid}/view",
                direct_url=dl_url,
                status="gated",
                status_note="Google Drive 24h download quota exceeded",
            )
        ]

    # Parse large-file virus scan confirmation form cleanly
    action_m = re.search(r'<form[^>]+id="download-form"[^>]+action="([^"]+)"', html_txt)
    action = html_lib.unescape(action_m.group(1)) if action_m else "https://drive.usercontent.google.com/download"
    params: dict[str, str] = {}
    for hm in re.finditer(r'<input[^>]+type="hidden"[^>]+name="([^"]+)"[^>]+value="([^"]*)"', html_txt):
        params[hm.group(1)] = html_lib.unescape(hm.group(2))
    params.setdefault("id", fid)
    params.setdefault("export", "download")
    params.setdefault("confirm", "t")
    confirmed_url = action + ("&" if "?" in action else "?") + urllib.parse.urlencode(params)

    name_m = re.search(r'class="uc-name-size"[^>]*><a[^>]*>([^<]+)</a>', html_txt)
    name = html_lib.unescape(name_m.group(1)).strip() if name_m else f"gdrive-{fid}"
    ext = _guess_ext(name)
    sz = None
    try:
        req2 = urllib.request.Request(confirmed_url, headers={"User-Agent": USER_AGENT, "Range": "bytes=0-15"})
        with opener.open(req2, timeout=10.0) as r2:
            h2 = {k.lower(): v for k, v in r2.headers.items()}
            ct2 = h2.get("content-type", "").lower()
            if "text/html" not in ct2:
                cd_name = _extract_filename_from_cd(h2.get("content-disposition", ""))
                if cd_name:
                    name = cd_name
                    ext = _guess_ext(name)
                sz = _parse_size_hdr(h2)
                confirmed_url = r2.geturl()
    except Exception:
        pass
    cookie_str = "; ".join(f"{c.name}={c.value}" for c in jar)
    return [
        StreamEntry(
            id="",
            title=name,
            filename=name,
            host="gdrive",
            source_url=f"https://drive.google.com/file/d/{fid}/view",
            direct_url=confirmed_url,
            size_bytes=sz,
            media_type=_classify_media_type(ext),
            ext=ext,
            headers={"Cookie": cookie_str} if cookie_str else {},
            badges=_infer_badges(name, ext),
            status="ready",
        )
    ]


def _parse_size_hdr(hdrs: dict[str, str]) -> int | None:
    cr = hdrs.get("content-range", "")
    if "/" in cr:
        tail = cr.rsplit("/", 1)[-1].strip()
        if tail.isdigit():
            return int(tail)
    cl = hdrs.get("content-length", "")
    return int(cl) if cl.isdigit() else None


def resolve_mediafire(url: str) -> list[StreamEntry]:
    m_folder = re.search(r"mediafire\.com/folder/([a-z0-9]+)", url, re.IGNORECASE)
    if m_folder:
        fkey = m_folder.group(1)
        api = f"https://www.mediafire.com/api/1.5/folder/get_content.php?content_type=files&folder_key={fkey}&response_format=json"
        _, _, _, body, _ = _http_request(api, timeout=8.0)
        data = json.loads(body.decode("utf-8", "ignore"))
        files = data.get("response", {}).get("folder_content", {}).get("files", [])
        results: list[StreamEntry] = []
        with ThreadPoolExecutor(max_workers=6) as ex:
            futs = [ex.submit(resolve_mediafire, f"https://www.mediafire.com/file/{f['quickkey']}/file") for f in files[:24] if f.get("quickkey")]
            for fut in as_completed(futs):
                try:
                    results.extend(fut.result())
                except Exception:
                    pass
        return results

    _, final_u, _, body, cookies = _http_request(url, timeout=10.0, with_cookies=True)
    text = body.decode("utf-8", "ignore")
    if _is_gated_html(text):
        return [
            StreamEntry(
                id="",
                title=url.rsplit("/", 1)[-1] or "MediaFire Share",
                filename=url.rsplit("/", 1)[-1],
                host="mediafire",
                source_url=url,
                direct_url=url,
                status="gated",
                status_note="MediaFire challenged / rate-limited request",
            )
        ]

    m_dl = (
        re.search(r'id="downloadButton"[^>]*href="(https?://[^"]+)"', text)
        or re.search(r'href="(https?://download\d+\.mediafire\.com/[^"]+)"', text)
    )
    if not m_dl:
        return [
            StreamEntry(
                id="",
                title="MediaFire Item",
                filename="",
                host="mediafire",
                source_url=final_u,
                direct_url=final_u,
                status="error",
                status_note="Could not find direct download link on MediaFire page",
            )
        ]
    direct = html_lib.unescape(m_dl.group(1))
    name = urllib.parse.unquote(direct.rsplit("/", 1)[-1].split("?", 1)[0])
    ext = _guess_ext(name, direct)
    sz = None
    try:
        _, _, hdrs, _, _ = _http_request(direct, headers={"Range": "bytes=0-15"}, timeout=8.0)
        sz = _parse_size_hdr(hdrs)
    except Exception:
        pass
    return [
        StreamEntry(
            id="",
            title=name,
            filename=name,
            host="mediafire",
            source_url=final_u,
            direct_url=direct,
            size_bytes=sz,
            media_type=_classify_media_type(ext),
            ext=ext,
            headers={"Cookie": cookies, "Referer": final_u} if cookies else {"Referer": final_u},
            badges=_infer_badges(name, ext),
            status="ready",
        )
    ]


def resolve_onedrive(url: str) -> list[StreamEntry]:
    _, final_u, _, _, _ = _http_request(url, headers={"Range": "bytes=0-63"}, timeout=10.0)
    b64 = base64.b64encode(final_u.encode("utf-8")).decode("ascii").rstrip("=").replace("/", "_").replace("+", "-")
    token = f"u!{b64}"
    api_url = f"https://api.onedrive.com/v1.0/shares/{token}/root?expand=children"
    try:
        _, _, _, body, _ = _http_request(api_url, headers={"Accept": "application/json"}, timeout=10.0)
        root = json.loads(body.decode("utf-8", "ignore"))
    except Exception as e:
        return [
            StreamEntry(
                id="",
                title="OneDrive Share",
                filename="",
                host="onedrive",
                source_url=final_u,
                direct_url=final_u,
                status="gated",
                status_note=f"OneDrive Shares API unavailable or gated ({e})",
            )
        ]

    nodes = root.get("children") or [root]
    out: list[StreamEntry] = []
    for n in nodes[:30]:
        dl = n.get("@microsoft.graph.downloadUrl")
        if not dl:
            continue
        name = n.get("name") or "onedrive-file"
        ext = _guess_ext(name)
        mime = n.get("file", {}).get("mimeType", "")
        out.append(
            StreamEntry(
                id="",
                title=name,
                filename=name,
                host="onedrive",
                source_url=final_u,
                direct_url=dl,
                size_bytes=n.get("size"),
                mime=mime,
                media_type=_classify_media_type(ext, mime),
                ext=ext,
                badges=_infer_badges(name, ext),
                status="ready",
            )
        )
    return out


def resolve_gofile(url: str) -> list[StreamEntry]:
    m = re.search(r"gofile\.io/d/([A-Za-z0-9_-]+)", url)
    if not m:
        return []
    cid = m.group(1)
    try:
        _, _, _, acc_body, _ = _http_request("https://api.gofile.io/accounts", method="POST", data=b"{}", timeout=8.0)
        token = json.loads(acc_body.decode("utf-8", "ignore")).get("data", {}).get("token", "")
        if not token:
            raise RuntimeError("No Gofile guest token")
        _, _, _, c_body, _ = _http_request(
            f"https://api.gofile.io/contents/{cid}?wt=4fd6sg89d7s6",
            headers={"Authorization": f"Bearer {token}"},
            timeout=8.0,
        )
        cdata = json.loads(c_body.decode("utf-8", "ignore"))
        children = cdata.get("data", {}).get("children", {})
        out: list[StreamEntry] = []
        for child in list(children.values())[:30]:
            if child.get("type") != "file":
                continue
            name = child.get("name") or "gofile-item"
            dl = child.get("link") or ""
            if not dl:
                continue
            ext = _guess_ext(name)
            mime = child.get("mimetype", "")
            out.append(
                StreamEntry(
                    id="",
                    title=name,
                    filename=name,
                    host="gofile",
                    source_url=url,
                    direct_url=dl,
                    size_bytes=child.get("size"),
                    mime=mime,
                    media_type=_classify_media_type(ext, mime),
                    ext=ext,
                    headers={"Cookie": f"accountToken={token}"},
                    badges=_infer_badges(name, ext),
                    status="ready",
                )
            )
        return out
    except Exception as e:
        return [
            StreamEntry(
                id="",
                title=f"Gofile ({cid})",
                filename=cid,
                host="gofile",
                source_url=url,
                direct_url=url,
                status="gated",
                status_note=f"Gofile API limited or password-protected ({e})",
            )
        ]


def resolve_gdflix(url: str) -> list[StreamEntry]:
    try:
        _, final_u, _, body, _ = _http_request(url, timeout=8.0)
        text = body.decode("utf-8", "ignore")
    except Exception as e:
        return [
            StreamEntry(
                id="",
                title="GDFlix Link",
                filename="",
                host="gdflix",
                source_url=url,
                direct_url=url,
                status="gated",
                status_note=f"GDFlix unreachable or blocked ({e})",
            )
        ]

    if _is_gated_html(text):
        return [
            StreamEntry(
                id="",
                title=url.rsplit("/", 1)[-1] or "GDFlix Protected Link",
                filename="",
                host="gdflix",
                source_url=final_u,
                direct_url=final_u,
                status="gated",
                status_note="Protected by Cloudflare / CAPTCHA — click Source to open in browser",
            )
        ]

    # Look cleanly for non-gated direct mirrors (Pixeldrain / Drive / Gofile / direct media)
    mirrors = [
        u for u in set(URL_EXTRACT_RE.findall(text))
        if detect_host(u) in ("pixeldrain", "gdrive", "mediafire", "gofile", "onedrive")
        or _guess_ext("", u) in MEDIA_EXTS
    ]
    resolved: list[StreamEntry] = []
    for mu in mirrors[:6]:
        resolved.extend(resolve_url(mu))
    if resolved:
        return resolved
    return [
        StreamEntry(
            id="",
            title="GDFlix Page",
            filename="",
            host="gdflix",
            source_url=final_u,
            direct_url=final_u,
            status="gated",
            status_note="No direct non-gated mirror links exposed; open source URL in browser",
        )
    ]


def resolve_opendir_or_page(url: str, depth: int = 0) -> list[StreamEntry]:
    _, final_u, hdrs, body, _ = _http_request(url, timeout=10.0)
    ct = hdrs.get("content-type", "").lower()

    # Handle M3U / M3U8 playlists directly
    if ".m3u" in final_u.lower() or "mpegurl" in ct:
        return _parse_m3u_text(body.decode("utf-8", "ignore"), final_u)

    # Handle direct downloadable media URL
    cd_name = _extract_filename_from_cd(hdrs.get("content-disposition", ""))
    ext = _guess_ext(cd_name, final_u)
    if "text/html" not in ct or ext in MEDIA_EXTS:
        name = cd_name or urllib.parse.unquote(final_u.rsplit("/", 1)[-1].split("?", 1)[0]) or "Direct Stream"
        return [
            StreamEntry(
                id="",
                title=name,
                filename=name,
                host="direct",
                source_url=final_u,
                direct_url=final_u,
                size_bytes=_parse_size_hdr(hdrs),
                mime=ct.split(";")[0],
                media_type=_classify_media_type(ext, ct),
                ext=ext,
                badges=_infer_badges(name, ext),
                status="ready",
            )
        ]

    html_txt = body.decode("utf-8", "ignore")
    is_dir = "<title>Index of" in html_txt or "<h1>Index of" in html_txt
    links = [html_lib.unescape(m.group(1)) for m in re.finditer(r'href=["\']([^"\'#]+)["\']', html_txt, re.IGNORECASE)]

    found_urls: list[str] = []
    subdirs: list[str] = []
    for href in links:
        if href in ("../", "/", "./") or href.startswith("?"):
            continue
        abs_u = urllib.parse.urljoin(final_u, href)
        h_host = detect_host(abs_u)
        h_ext = _guess_ext("", abs_u)
        if h_host in ("pixeldrain", "gdrive", "mediafire", "onedrive", "gofile", "gdflix", "archive"):
            found_urls.append(abs_u)
        elif h_ext in MEDIA_EXTS:
            found_urls.append(abs_u)
        elif is_dir and abs_u.endswith("/") and abs_u.startswith(final_u) and depth < 1:
            subdirs.append(abs_u)

    # Also mine plain-text URLs pasted inside pages (e.g. GitHub raw / Pastes / markdown)
    for raw_u in URL_EXTRACT_RE.findall(html_txt):
        if detect_host(raw_u) in ("pixeldrain", "gdrive", "mediafire", "onedrive", "gofile", "gdflix"):
            found_urls.append(raw_u)

    dedup = list(dict.fromkeys(found_urls))[:30]
    entries: list[StreamEntry] = []
    with ThreadPoolExecutor(max_workers=8) as ex:
        futs = []
        for u in dedup:
            h = detect_host(u)
            if h != "direct":
                futs.append(ex.submit(resolve_url, u))
            else:
                fname = urllib.parse.unquote(u.rsplit("/", 1)[-1].split("?", 1)[0])
                fext = _guess_ext(fname)
                entries.append(
                    StreamEntry(
                        id="",
                        title=fname,
                        filename=fname,
                        host="opendir" if is_dir else "direct",
                        source_url=final_u,
                        direct_url=u,
                        media_type=_classify_media_type(fext),
                        ext=fext,
                        badges=_infer_badges(fname, fext),
                        status="ready",
                    )
                )
        for sd in subdirs[:4]:
            futs.append(ex.submit(resolve_opendir_or_page, sd, depth + 1))
        for fut in as_completed(futs):
            try:
                entries.extend(fut.result())
            except Exception:
                pass
    return entries


def _parse_m3u_text(text: str, source_url: str) -> list[StreamEntry]:
    entries: list[StreamEntry] = []
    cur_title = ""
    for line in text.splitlines():
        s = line.strip()
        if not s:
            continue
        if s.startswith("#EXTINF"):
            cur_title = s.split(",", 1)[-1].strip() if "," in s else ""
        elif s.startswith("http://") or s.startswith("https://"):
            fname = urllib.parse.unquote(s.rsplit("/", 1)[-1].split("?", 1)[0])
            ext = _guess_ext(fname, s)
            host = detect_host(s)
            entries.append(
                StreamEntry(
                    id="",
                    title=cur_title or fname or s,
                    filename=fname,
                    host=host if host != "direct" else "direct",
                    source_url=source_url,
                    direct_url=s,
                    media_type=_classify_media_type(ext),
                    ext=ext,
                    badges=_infer_badges(f"{cur_title} {fname}", ext),
                    status="ready",
                )
            )
            cur_title = ""
    return entries


def resolve_archive_item(url: str) -> list[StreamEntry]:
    m = re.search(r"archive\.org/(?:details|metadata|download)/([A-Za-z0-9_.-]+)", url)
    if not m:
        return []
    ident = m.group(1)
    _, _, _, body, _ = _http_request(f"https://archive.org/metadata/{ident}", timeout=8.0)
    data = json.loads(body.decode("utf-8", "ignore"))
    title = data.get("metadata", {}).get("title") or ident
    out: list[StreamEntry] = []
    for f in data.get("files", []):
        fname = f.get("name") or ""
        ext = _guess_ext(fname)
        if ext not in MEDIA_EXTS:
            continue
        sz = int(f["size"]) if str(f.get("size", "")).isdigit() else None
        out.append(
            StreamEntry(
                id="",
                title=f"{title} — {fname}",
                filename=fname,
                host="archive",
                source_url=f"https://archive.org/details/{ident}",
                direct_url=f"https://archive.org/download/{ident}/{urllib.parse.quote(fname)}",
                size_bytes=sz,
                media_type=_classify_media_type(ext),
                ext=ext,
                badges=_infer_badges(f"{title} {fname} {f.get('format', '')}", ext),
                status="ready",
            )
        )
    return out


def resolve_url(url: str) -> list[StreamEntry]:
    host = detect_host(url)
    try:
        if host == "pixeldrain":
            return resolve_pixeldrain(url)
        if host == "gdrive":
            return resolve_gdrive(url)
        if host == "mediafire":
            return resolve_mediafire(url)
        if host == "onedrive":
            return resolve_onedrive(url)
        if host == "gofile":
            return resolve_gofile(url)
        if host == "gdflix":
            return resolve_gdflix(url)
        if host == "archive":
            return resolve_archive_item(url)
        if host == "wikimedia":
            # Wikimedia upload URLs are already direct-download links; the
            # generic page resolver would mis-handle them, so pass through.
            return resolve_opendir_or_page(url)
        return resolve_opendir_or_page(url)
    except Exception as e:
        return [
            StreamEntry(
                id="",
                title=url.rsplit("/", 1)[-1] or url,
                filename=url,
                host=host,
                source_url=url,
                direct_url=url,
                status="error",
                status_note=str(e),
            )
        ]


# ---------------------------------------------------------------------------
# Fast Concurrent Public Search Providers
# ---------------------------------------------------------------------------

def _search_archive(query: str, limit: int = 8, scope: str = "all") -> list[StreamEntry]:
    media_clause = {
        "video": "mediatype:(movies)",
        "audio": "mediatype:(audio OR etree)",
        "books": "mediatype:(texts)",
        "software": "mediatype:(software OR data)",
    }.get(scope, "mediatype:(movies OR audio)")
    params = urllib.parse.urlencode(
        {
            "q": f"({query}) AND {media_clause}",
            "fl[]": ["identifier", "title", "mediatype", "downloads"],
            "sort[]": "downloads desc",
            "rows": limit,
            "page": 1,
            "output": "json",
        },
        doseq=True,
    )
    _, _, _, body, _ = _http_request(f"https://archive.org/advancedsearch.php?{params}", timeout=8.0)
    docs = json.loads(body.decode("utf-8", "ignore")).get("response", {}).get("docs", [])
    results: list[StreamEntry] = []
    with ThreadPoolExecutor(max_workers=6) as ex:
        futs = [ex.submit(_fetch_archive_best_files, d, scope) for d in docs]
        for fut in as_completed(futs):
            try:
                results.extend(fut.result())
            except Exception:
                pass
    return results


def _fetch_archive_best_files(doc: dict[str, Any], scope: str = "all") -> list[StreamEntry]:
    ident = doc.get("identifier", "")
    if not ident:
        return []
    title = str(doc.get("title") or ident)
    _, _, _, body, _ = _http_request(f"https://archive.org/metadata/{ident}/files", timeout=7.0)
    files = json.loads(body.decode("utf-8", "ignore")).get("result", [])
    allowed_exts = {
        "video": VIDEO_EXTS,
        "audio": AUDIO_EXTS,
        "books": DOC_EXTS | MEDIA_EXTS,
        "software": SOFT_EXTS | MEDIA_EXTS,
    }.get(scope, MEDIA_EXTS)
    picks: list[StreamEntry] = []
    for f in files:
        fname = f.get("name") or ""
        ext = _guess_ext(fname)
        if ext not in allowed_exts or "_512kb.mp4" in fname.lower():
            continue
        sz = int(f["size"]) if str(f.get("size", "")).isdigit() else None
        picks.append(
            StreamEntry(
                id="",
                title=title,
                filename=fname,
                host="archive",
                source_url=f"https://archive.org/details/{ident}",
                direct_url=f"https://archive.org/download/{ident}/{urllib.parse.quote(fname)}",
                size_bytes=sz,
                media_type=_classify_media_type(ext),
                ext=ext,
                badges=_infer_badges(f"{title} {fname} {f.get('format', '')}", ext),
                status="ready",
            )
        )
    picks.sort(key=lambda x: x.size_bytes or 0, reverse=True)
    return picks[:2]


def _search_wikimedia(query: str, limit: int = 8, scope: str = "all") -> list[StreamEntry]:
    filetype_filter = {
        "video": "filetype:video",
        "audio": "filetype:audio",
    }.get(scope, "filetype:video|audio")
    params = urllib.parse.urlencode(
        {
            "action": "query",
            "generator": "search",
            "gsrsearch": f"{query} {filetype_filter}",
            "gsrnamespace": 6,
            "gsrlimit": limit,
            "prop": "imageinfo",
            "iiprop": "url|size|mime",
            "format": "json",
        }
    )
    _, _, _, body, _ = _http_request(
        f"https://commons.wikimedia.org/w/api.php?{params}",
        headers={"User-Agent": UA_API},
        timeout=8.0,
    )
    pages = json.loads(body.decode("utf-8", "ignore")).get("query", {}).get("pages", {})
    out: list[StreamEntry] = []
    for p in pages.values():
        ii = (p.get("imageinfo") or [{}])[0]
        u = ii.get("url") or ""
        if not u:
            continue
        name = str(p.get("title", "")).removeprefix("File:") or u.rsplit("/", 1)[-1]
        ext = _guess_ext(name, u)
        mime = ii.get("mime", "")
        out.append(
            StreamEntry(
                id="",
                title=name,
                filename=name,
                host="wikimedia",
                source_url=ii.get("descriptionurl") or u,
                direct_url=u,
                size_bytes=ii.get("size"),
                mime=mime,
                media_type=_classify_media_type(ext, mime),
                ext=ext,
                badges=_infer_badges(name, ext),
                status="ready",
            )
        )
    return out


def _search_openverse(query: str, limit: int = 10) -> list[StreamEntry]:
    params = urllib.parse.urlencode({"q": query, "page_size": limit})
    _, _, _, body, _ = _http_request(
        f"https://api.openverse.org/v1/audio/?{params}",
        headers={"User-Agent": UA_API, "Accept": "application/json"},
        timeout=8.0,
    )
    items = json.loads(body.decode("utf-8", "ignore")).get("results", [])
    out: list[StreamEntry] = []
    for item in items:
        u = item.get("url") or ""
        if not u:
            continue
        title = str(item.get("title") or "").strip() or u.rsplit("/", 1)[-1]
        creator = str(item.get("creator") or "").strip()
        full_title = f"{title} — {creator}" if creator and creator.lower() not in title.lower() else title
        fname = urllib.parse.unquote(u.rsplit("/", 1)[-1].split("?", 1)[0]) or title
        ext = _guess_ext(fname, u)
        ftype = str(item.get("filetype") or "").lower()
        if not ext and ftype in ("mp3", "ogg", "flac", "wav", "m4a", "opus"):
            ext = f".{ftype}"
        mime = f"audio/{ftype}" if ftype else ""
        badges = _infer_badges(f"{full_title} {ftype}", ext)
        dur_ms = item.get("duration")
        if isinstance(dur_ms, (int, float)) and dur_ms > 0:
            mins, secs = divmod(int(dur_ms // 1000), 60)
            badges.append(f"{mins}:{secs:02d}")
        out.append(
            StreamEntry(
                id="",
                title=full_title,
                filename=fname,
                host="openverse",
                source_url=item.get("foreign_landing_url") or u,
                direct_url=u,
                size_bytes=item.get("filesize"),
                mime=mime,
                media_type="audio",
                ext=ext,
                badges=badges[:7],
                status="ready",
            )
        )
    return out


def _search_github_lists(query: str, host_filter: str) -> list[StreamEntry]:
    host_kw = {
        "pixeldrain": "pixeldrain",
        "gdrive": "drive.google.com",
        "mediafire": "mediafire",
        "onedrive": "1drv.ms OR onedrive",
        "gofile": "gofile",
    }.get(host_filter, "pixeldrain OR drive.google.com OR mediafire OR m3u8 OR mp3 OR flac")
    q = f"{query} ({host_kw})"
    u = f"https://api.github.com/search/repositories?q={urllib.parse.quote(q)}&sort=stars&per_page=4"
    _, _, _, body, _ = _http_request(u, headers={"User-Agent": UA_API, "Accept": "application/vnd.github+json"}, timeout=8.0)
    repos = json.loads(body.decode("utf-8", "ignore")).get("items", [])
    extracted_urls: list[str] = []
    for r in repos[:3]:
        full_name = r.get("full_name", "")
        branch = r.get("default_branch", "main")
        if not full_name:
            continue
        candidate_files = ["README.md"]
        try:
            _, _, _, tree_body, _ = _http_request(
                f"https://api.github.com/repos/{full_name}/git/trees/{branch}",
                headers={"User-Agent": UA_API, "Accept": "application/vnd.github+json"},
                timeout=6.0,
            )
            tree = json.loads(tree_body.decode("utf-8", "ignore")).get("tree", [])
            for node in tree:
                p = str(node.get("path", ""))
                if node.get("type") == "blob" and p.lower().endswith((".m3u", ".m3u8", ".md", ".txt")):
                    if p not in candidate_files:
                        candidate_files.append(p)
        except Exception:
            pass
        for fname in candidate_files[:4]:
            try:
                _, _, _, raw, _ = _http_request(
                    f"https://raw.githubusercontent.com/{full_name}/{branch}/{urllib.parse.quote(fname)}",
                    headers={"User-Agent": UA_API},
                    timeout=6.0,
                    max_bytes=200_000,
                )
                txt = raw.decode("utf-8", "ignore")
                for candidate in URL_EXTRACT_RE.findall(txt):
                    if detect_host(candidate) in ("pixeldrain", "gdrive", "mediafire", "onedrive", "gofile") or _guess_ext("", candidate) in MEDIA_EXTS:
                        extracted_urls.append(candidate)
            except Exception:
                pass
    out: list[StreamEntry] = []
    with ThreadPoolExecutor(max_workers=6) as ex:
        futs = [ex.submit(resolve_url, link) for link in list(dict.fromkeys(extracted_urls))[:10]]
        for fut in as_completed(futs):
            try:
                out.extend(fut.result())
            except Exception:
                pass
    return out


def _build_host_site_query(query: str, host_filter: str) -> str:
    site_map = {
        "pixeldrain": "site:pixeldrain.com",
        "gdrive": "site:drive.google.com",
        "mediafire": "site:mediafire.com",
        "onedrive": "site:1drv.ms OR site:onedrive.live.com",
        "gofile": "site:gofile.io",
        "gdflix": "site:gdflix",
        "opendir": 'intitle:"index of" (mkv OR mp4 OR flac OR mp3)',
    }
    prefix = site_map.get(host_filter, "(site:pixeldrain.com OR site:drive.google.com OR site:mediafire.com OR site:1drv.ms OR site:gofile.io)")
    return f"{prefix} {query}"


def _search_web_indexers(query: str, host_filter: str, config: dict[str, Any]) -> list[StreamEntry]:
    search_q = _build_host_site_query(query, host_filter)
    discovered_urls: list[str] = []

    searx_url = str(config.get("searxng_url") or "").strip().rstrip("/")
    if searx_url:
        try:
            u = f"{searx_url}/search?q={urllib.parse.quote(search_q)}&format=json"
            _, _, _, body, _ = _http_request(u, headers={"User-Agent": UA_API, "Accept": "application/json"}, timeout=8.0)
            for res in json.loads(body.decode("utf-8", "ignore")).get("results", [])[:12]:
                if res.get("url"):
                    discovered_urls.append(res["url"])
        except Exception:
            pass

    brave_key = str(config.get("brave_api_key") or "").strip()
    if brave_key:
        try:
            u = f"https://api.search.brave.com/res/v1/web/search?q={urllib.parse.quote(search_q)}&count=12"
            _, _, _, body, _ = _http_request(
                u,
                headers={"Accept": "application/json", "X-Subscription-Token": brave_key},
                timeout=8.0,
            )
            for res in json.loads(body.decode("utf-8", "ignore")).get("web", {}).get("results", []):
                if res.get("url"):
                    discovered_urls.append(res["url"])
        except Exception:
            pass

    gcse_key = str(config.get("google_cse_key") or "").strip()
    gcse_cx = str(config.get("google_cse_cx") or "").strip()
    if gcse_key and gcse_cx:
        try:
            params = urllib.parse.urlencode({"key": gcse_key, "cx": gcse_cx, "q": search_q, "num": 10})
            _, _, _, body, _ = _http_request(
                f"https://www.googleapis.com/customsearch/v1?{params}",
                headers={"Accept": "application/json"},
                timeout=8.0,
            )
            for res in json.loads(body.decode("utf-8", "ignore")).get("items", []):
                if res.get("link"):
                    discovered_urls.append(res["link"])
        except Exception:
            pass

    if not discovered_urls:
        return []

    out: list[StreamEntry] = []
    with ThreadPoolExecutor(max_workers=8) as ex:
        futs = [ex.submit(resolve_url, u) for u in list(dict.fromkeys(discovered_urls))[:12]]
        for fut in as_completed(futs):
            try:
                out.extend(fut.result())
            except Exception:
                pass
    return out


def _ddg_discover(search_q: str, keep) -> list[str]:
    """Query DuckDuckGo's no-JS HTML endpoints (no API key, no cookies, no device
    ID) and return result URLs that pass the ``keep`` predicate. DDG permits
    ``site:`` operators and serves a parseable HTML page to plain HTTP clients.

    Robustness: tries the ``html.`` then ``lite.`` endpoints; a 202/403/429
    anti-bot / throttle response is treated as a soft miss so the caller can fall
    through to the next discovery source instead of surfacing an error.
    """
    found: list[str] = []
    endpoints = ("https://html.duckduckgo.com/html/", "https://lite.duckduckgo.com/lite/")
    data = urllib.parse.urlencode({"q": search_q, "kl": "us-en"}).encode("utf-8")
    for endpoint in endpoints:
        if found:
            break
        try:
            status, _, _, body, _ = _http_request(
                endpoint,
                method="POST",
                data=data,
                headers={"Content-Type": "application/x-www-form-urlencoded", "Accept": "text/html"},
                timeout=9.0,
            )
            # 202 = anti-bot challenge, 429 = throttled: soft-fail to next source.
            if status != 200:
                continue
            txt = body.decode("utf-8", "ignore")
            if "result__a" not in txt and "result-link" not in txt:
                continue  # challenge / empty page
            # Primary: real result anchors carry class="result__a" (html) or
            # class="result-link" (lite).
            for m in re.finditer(r'<a[^>]+class="(?:result__a|result-link)"[^>]+href="([^"]+)"', txt):
                u = html_lib.unescape(m.group(1))
                um = re.search(r"uddg=([^&]+)", u)
                if um:
                    u = urllib.parse.unquote(um.group(1))
                if u.startswith("http") and keep(u):
                    found.append(u)
            # Fallback: scan every external href if the class match found nothing.
            if not found:
                for m in re.finditer(r'href="(https?://[^"]+)"', txt):
                    u = html_lib.unescape(m.group(1))
                    if "duckduckgo" in u:
                        continue
                    if keep(u):
                        found.append(u)
        except Exception:
            continue
    return found


def _searxng_discover(base: str, search_q: str, keep) -> list[str]:
    """Best-effort SearXNG discovery (JSON API first, then HTML). Many public
    instances now gate GET requests behind an anti-bot wall, so this is only a
    secondary source after DuckDuckGo."""
    found: list[str] = []
    try:
        params = urllib.parse.urlencode({"q": search_q, "format": "json", "safesearch": "0"})
        status, _, hdrs, body, _ = _http_request(
            f"{base.rstrip('/')}/search?{params}",
            headers={"Accept": "application/json"},
            timeout=6.0,
        )
        if status == 200 and "application/json" in hdrs.get("content-type", ""):
            for res in json.loads(body.decode("utf-8", "ignore")).get("results", [])[:25]:
                u = res.get("url") or ""
                if u and keep(u):
                    found.append(u)
    except Exception:
        pass
    return found


def _search_public_web(query: str, host_filter: str) -> list[StreamEntry]:
    """Zero-config multi-host discovery.

    Runs with NO API key and NO user configuration. Builds a site:-scoped query
    so plain text searches surface Pixeldrain / Gofile / MediaFire / Google Drive
    / OneDrive share links, then resolves each discovered URL through the normal
    host resolvers. DuckDuckGo's no-JS HTML endpoint is the primary source (it
    reliably serves results to plain HTTP clients); public SearXNG instances are
    tried only as a secondary source.

    Privacy: only the generic spoofed User-Agent and the query text leave the
    machine. No cookies, no device ID, no account, and no local IP are ever sent.
    """
    search_q = _build_host_site_query(query, host_filter)
    target_hosts = ("pixeldrain", "gdrive", "mediafire", "onedrive", "gofile", "gdflix", "archive", "wikimedia")

    def _keep(u: str) -> bool:
        return detect_host(u) in target_hosts or _guess_ext("", u) in MEDIA_EXTS

    discovered_urls: list[str] = _ddg_discover(search_q, _keep)

    if not discovered_urls:
        for base in PUBLIC_SEARXNG_INSTANCES:
            discovered_urls = _searxng_discover(base, search_q, _keep)
            if discovered_urls:
                break

    if not discovered_urls:
        return []

    out: list[StreamEntry] = []
    with ThreadPoolExecutor(max_workers=8) as ex:
        futs = [ex.submit(resolve_url, u) for u in list(dict.fromkeys(discovered_urls))[:14]]
        for fut in as_completed(futs):
            try:
                out.extend(fut.result())
            except Exception:
                pass
    return out


def _search_saved_sources(query: str, config: dict[str, Any]) -> list[StreamEntry]:
    sources = [str(u).strip() for u in (config.get("saved_sources") or []) if str(u).strip()]
    if not sources:
        return []
    tokens = [t for t in re.split(r"[^a-z0-9]+", query.lower()) if len(t) >= 2]
    all_entries: list[StreamEntry] = []
    for src in sources[:10]:
        cached = REGISTRY.get_search(f"SAVED_SRC|{src}", ttl_sec=600.0)
        if cached and "entries" in cached:
            all_entries.extend(cached["entries"])
            continue
        resolved = resolve_url(src)
        REGISTRY.put_search(f"SAVED_SRC|{src}", {"entries": resolved})
        all_entries.extend(resolved)
    if not tokens:
        return all_entries
    matched: list[StreamEntry] = []
    for e in all_entries:
        hay = f"{e.title} {e.filename} {e.direct_url}".lower()
        if any(t in hay for t in tokens):
            matched.append(e)
    return matched


def mine_or_search(
    raw_query: str,
    host_filter: str = "all",
    sort_mode: str = "score",
    auto_probe_top: int = 4,
    config: dict[str, Any] | None = None,
    scope: str = "all",
) -> dict[str, Any]:
    t0 = time.perf_counter()
    cfg = config or {}
    q = (raw_query or "").strip()
    scope_clean = (scope or "all").strip().lower() or "all"
    indexer_sig = bool(cfg.get("searxng_url") or cfg.get("brave_api_key") or (cfg.get("google_cse_key") and cfg.get("google_cse_cx")) or cfg.get("saved_sources"))
    cache_key = f"{q}|{host_filter}|{sort_mode}|{scope_clean}|{indexer_sig}"
    cached = REGISTRY.get_search(cache_key)
    if cached:
        return {**cached, "cached": True, "latency_ms": int((time.perf_counter() - t0) * 1000)}

    urls_in_input = list(dict.fromkeys(URL_EXTRACT_RE.findall(q)))
    entries: list[StreamEntry] = []
    provider_counts: dict[str, int] = {}

    if urls_in_input:
        with ThreadPoolExecutor(max_workers=10) as ex:
            futs = [ex.submit(resolve_url, u) for u in urls_in_input[:24]]
            for fut in as_completed(futs):
                try:
                    entries.extend(fut.result())
                except Exception:
                    pass
    elif q:
        provider_futures: dict[Any, str] = {}
        with ThreadPoolExecutor(max_workers=8) as ex:
            if host_filter in ("all", "archive"):
                # Cap Archive.org lower on broad "all" searches so it does not
                # monopolise page one now that multi-host discovery also runs.
                archive_limit = 4 if host_filter == "all" else 8
                provider_futures[ex.submit(_search_archive, q, archive_limit, scope_clean)] = "archive"
            if host_filter in ("all", "wikimedia") and scope_clean in ("all", "video", "audio"):
                provider_futures[ex.submit(_search_wikimedia, q, 8, scope_clean)] = "wikimedia"
            if host_filter in ("all", "openverse") and scope_clean in ("all", "audio"):
                provider_futures[ex.submit(_search_openverse, q, 10)] = "openverse"
            if host_filter in ("all", "pixeldrain", "gdrive", "mediafire", "onedrive", "gofile"):
                provider_futures[ex.submit(_search_github_lists, q, host_filter)] = "github_lists"
            # Zero-config multi-host discovery: always run the public SearXNG
            # fallback for locker hosts so a plain query returns Pixeldrain /
            # Gofile / MediaFire / GDrive / OneDrive links without any API key.
            if host_filter in ("all", "pixeldrain", "gdrive", "mediafire", "onedrive", "gofile", "gdflix", "opendir"):
                provider_futures[ex.submit(_search_public_web, q, host_filter)] = "public_web"
            if cfg.get("saved_sources"):
                provider_futures[ex.submit(_search_saved_sources, q, cfg)] = "saved_sources"
            if cfg.get("searxng_url") or cfg.get("brave_api_key") or (cfg.get("google_cse_key") and cfg.get("google_cse_cx")):
                provider_futures[ex.submit(_search_web_indexers, q, host_filter, cfg)] = "web_indexer"

            for fut in as_completed(provider_futures):
                pname = provider_futures[fut]
                try:
                    res_list = fut.result()
                    provider_counts[pname] = len(res_list)
                    entries.extend(res_list)
                except Exception:
                    provider_counts[pname] = 0

    if host_filter != "all":
        entries = [e for e in entries if e.host == host_filter]

    if scope_clean == "video":
        entries = [e for e in entries if e.media_type == "video" or e.status != "ready"]
    elif scope_clean == "audio":
        entries = [e for e in entries if e.media_type == "audio" or e.status != "ready"]
    elif scope_clean == "books":
        entries = [e for e in entries if e.ext in DOC_EXTS or (e.media_type == "other" and e.ext not in SOFT_EXTS)]
    elif scope_clean == "software":
        entries = [e for e in entries if e.ext in SOFT_EXTS or e.media_type == "other"]

    seen: set[str] = set()
    registered: list[StreamEntry] = []
    query_for_score = "" if urls_in_input else q
    for e in entries:
        dk = f"{e.host}|{e.direct_url or e.source_url}"
        if dk in seen:
            continue
        seen.add(dk)
        e.score = score_entry(e, query_for_score)
        registered.append(REGISTRY.register(e))

    if sort_mode == "size":
        registered.sort(key=lambda x: x.size_bytes or 0, reverse=True)
    elif sort_mode == "quality":
        registered.sort(key=lambda x: (x.score.get("quality", 0), x.score.get("total", 0)), reverse=True)
    elif sort_mode == "match":
        registered.sort(key=lambda x: (x.score.get("match", 0), x.score.get("total", 0)), reverse=True)
    elif sort_mode == "reliability":
        registered.sort(key=lambda x: (x.score.get("reliability", 0), x.score.get("total", 0)), reverse=True)
    else:
        registered.sort(key=lambda x: x.score.get("total", 0), reverse=True)

    probe_targets = [e for e in registered if e.status == "ready" and e.mediainfo is None and e.media_type in ("video", "audio")][:auto_probe_top]
    if probe_targets:
        with ThreadPoolExecutor(max_workers=4) as ex:
            futs = {ex.submit(probe_media_url, e.direct_url, e.filename or e.title, e.size_bytes, e.headers): e for e in probe_targets}
            for fut, item in futs.items():
                try:
                    item.mediainfo = fut.result()
                    if item.mediainfo.get("size_bytes") and not item.size_bytes:
                        item.size_bytes = item.mediainfo["size_bytes"]
                except Exception:
                    pass

    locker_hosts = {"pixeldrain", "gdrive", "mediafire", "onedrive", "gofile", "gdflix", "opendir"}
    has_web_indexer = bool(cfg.get("searxng_url") or cfg.get("brave_api_key") or (cfg.get("google_cse_key") and cfg.get("google_cse_cx")))
    host_note = ""
    if not urls_in_input and host_filter in locker_hosts and not registered:
        host_note = (
            f"{host_filter.upper()} has no public global search index. VaultIndex tried zero-config web "
            "discovery (DuckDuckGo / public SearXNG), but it returned nothing — the engine may be "
            "temporarily throttling this network. Paste a share URL / folder link, save a folder/M3U8 "
            "source under ⚙ Indexes, or add a Brave/Google/SearXNG key for a dedicated indexer."
        )

    payload = {
        "ok": True,
        "mode": "mine" if urls_in_input else "search",
        "query": q,
        "host": host_filter,
        "count": len(registered),
        "latency_ms": int((time.perf_counter() - t0) * 1000),
        "cached": False,
        "provider_counts": provider_counts,
        "has_web_indexer": has_web_indexer,
        "host_note": host_note,
        "results": [serialize_entry(e) for e in registered],
    }
    if registered:
        REGISTRY.put_search(cache_key, payload)
    return payload


def probe_entry_mediainfo(stream_id: str) -> dict[str, Any]:
    entry = REGISTRY.get(stream_id)
    if not entry:
        return {"ok": False, "error": "Unknown stream ID (re-run search to refresh session)"}
    if entry.status != "ready":
        return {"ok": False, "error": entry.status_note or f"Host status: {entry.status}"}
    if entry.mediainfo is not None:
        return {**entry.mediainfo, "cached": True, "stream_id": entry.id}
    mi = probe_media_url(entry.direct_url, entry.filename or entry.title, entry.size_bytes, entry.headers)
    entry.mediainfo = mi
    if mi.get("size_bytes") and not entry.size_bytes:
        entry.size_bytes = mi["size_bytes"]
    return {**mi, "cached": False, "stream_id": entry.id}


def serialize_entry(e: StreamEntry) -> dict[str, Any]:
    return {
        "id": e.id,
        "title": e.title,
        "filename": e.filename,
        "host": e.host,
        "source_url": e.source_url,
        "direct_url": e.direct_url,
        "proxy_url": f"/proxy/{e.id}",
        "download_url": f"/download/{e.id}",
        "size_bytes": e.size_bytes,
        "size_label": format_bytes(e.size_bytes),
        "mime": e.mime,
        "media_type": e.media_type,
        "ext": e.ext,
        "status": e.status,
        "status_note": e.status_note,
        "badges": e.badges,
        "score": e.score,
        "mediainfo": e.mediainfo,
    }
