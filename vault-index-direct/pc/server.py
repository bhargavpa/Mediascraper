#!/usr/bin/env python3
"""VaultIndex Direct — Fast local server, Range streaming proxy, MediaInfo & M3U8 host."""

from __future__ import annotations

import argparse
import http.server
import json
import os
from pathlib import Path
import re
import socket
import ssl
import threading
import urllib.error
import urllib.parse
import urllib.request
import webbrowser

from mediainfo_probe import USER_AGENT
from resolvers import REGISTRY, is_safe_public_url, mine_or_search, probe_entry_mediainfo

ROOT = Path(__file__).resolve().parent
PLAYLISTS_DIR = ROOT / "playlists"
CONFIG_PATH = ROOT / "config.json"
SLUG_RE = re.compile(r"^[a-z0-9][a-z0-9_-]{0,79}$")
MAX_BODY_BYTES = 2 * 1024 * 1024
PROXY_CHUNK_SIZE = 65_536


def load_config() -> dict:
    default_cfg = {
        "searxng_url": "",
        "brave_api_key": "",
        "google_cse_key": "",
        "google_cse_cx": "",
        "saved_sources": [],
    }
    if not CONFIG_PATH.exists():
        return default_cfg
    try:
        loaded = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
        if isinstance(loaded, dict):
            default_cfg.update(loaded)
    except Exception:
        pass
    return default_cfg


def save_config(data: dict) -> dict:
    cfg = load_config()
    for k in ("searxng_url", "brave_api_key", "google_cse_key", "google_cse_cx"):
        if k in data:
            cfg[k] = str(data[k] or "").strip()
    if "saved_sources" in data and isinstance(data["saved_sources"], list):
        cfg["saved_sources"] = [str(u).strip() for u in data["saved_sources"] if str(u).strip()][:25]
    CONFIG_PATH.write_text(json.dumps(cfg, indent=2), encoding="utf-8")
    return cfg


def get_lan_ip() -> str:
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        sock.connect(("8.8.8.8", 80))
        return sock.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        sock.close()


def sanitize_slug(raw: str) -> str:
    slug = re.sub(r"[^a-z0-9_-]+", "-", (raw or "").strip().lower()).strip("-_")
    if not slug:
        slug = "direct-bucket"
    slug = slug[:80]
    return slug if SLUG_RE.match(slug) else "direct-bucket"


def safe_filename(name: str) -> str:
    cleaned = re.sub(r'[\r\n"\\/]+', "_", (name or "media.bin").strip())
    return cleaned[:160] or "media.bin"


class VaultDirectHandler(http.server.SimpleHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_bind_host = "127.0.0.1"
    server_port = 8780
    lan_ip = "127.0.0.1"

    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(ROOT), **kwargs)

    def end_headers(self) -> None:
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, HEAD, POST, DELETE, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, Range")
        self.send_header("Access-Control-Expose-Headers", "Content-Range, Content-Length, Accept-Ranges")
        super().end_headers()

    def guess_type(self, path: str) -> str:
        low = path.lower()
        if low.endswith(".m3u8"):
            return "application/vnd.apple.mpegurl; charset=utf-8"
        if low.endswith(".m3u"):
            return "audio/x-mpegurl; charset=utf-8"
        return super().guess_type(path)

    def _send_json(self, code: int, payload: dict) -> None:
        body = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self) -> None:
        self.send_response(204)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_HEAD(self) -> None:
        path_only = urllib.parse.unquote(self.path.split("?", 1)[0])
        if path_only.startswith("/proxy/") or path_only.startswith("/download/"):
            stream_id = path_only.rsplit("/", 1)[-1]
            self._handle_stream_proxy(stream_id, head_only=True, attachment=path_only.startswith("/download/"))
            return
        super().do_HEAD()

    def do_GET(self) -> None:
        parsed = urllib.parse.urlsplit(self.path)
        path_only = urllib.parse.unquote(parsed.path)
        qs = urllib.parse.parse_qs(parsed.query)

        if path_only in ("/", "/index.html"):
            index_file = ROOT / "index.html"
            if index_file.exists():
                body = index_file.read_bytes()
                self.send_response(200)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)
                return

        if path_only == "/api/health":
            self._send_json(
                200,
                {
                    "ok": True,
                    "app": "VaultIndex Direct",
                    "bind": self.server_bind_host,
                    "port": self.server_port,
                    "lan_ip": self.lan_ip,
                    "lan_enabled": self.server_bind_host == "0.0.0.0",
                    "cache": REGISTRY.stats(),
                },
            )
            return

        if path_only == "/api/config":
            self._send_json(200, {"ok": True, "config": load_config()})
            return

        if path_only == "/api/search":
            q = (qs.get("q", [""])[0]).strip()
            host = (qs.get("host", ["all"])[0]).strip().lower() or "all"
            scope = (qs.get("scope", ["all"])[0]).strip().lower() or "all"
            sort = (qs.get("sort", ["score"])[0]).strip().lower() or "score"
            probe_top = int(qs.get("probe", ["0"])[0]) if qs.get("probe", ["0"])[0].isdigit() else 0
            if not q:
                self._send_json(200, {"ok": True, "mode": "idle", "count": 0, "latency_ms": 0, "results": []})
                return
            payload = mine_or_search(q, host_filter=host, sort_mode=sort, auto_probe_top=min(probe_top, 6), config=load_config(), scope=scope)
            self._send_json(200, payload)
            return

        if path_only == "/api/mediainfo":
            stream_id = (qs.get("id", [""])[0]).strip()
            if not stream_id:
                self._send_json(400, {"ok": False, "error": "Missing id parameter"})
                return
            res = probe_entry_mediainfo(stream_id)
            self._send_json(200 if res.get("ok") else 404, res)
            return

        if path_only.startswith("/proxy/") or path_only.startswith("/download/"):
            stream_id = path_only.rsplit("/", 1)[-1]
            self._handle_stream_proxy(stream_id, head_only=False, attachment=path_only.startswith("/download/"))
            return

        if path_only == "/api/playlists":
            PLAYLISTS_DIR.mkdir(exist_ok=True)
            items = []
            for p in sorted(PLAYLISTS_DIR.glob("*.m3u8")):
                slug = p.stem
                items.append(
                    {
                        "slug": slug,
                        "m3u8_url": f"http://127.0.0.1:{self.server_port}/playlists/{slug}.m3u8",
                        "lan_m3u8_url": (
                            f"http://{self.lan_ip}:{self.server_port}/playlists/{slug}.m3u8"
                            if self.server_bind_host == "0.0.0.0"
                            else None
                        ),
                    }
                )
            self._send_json(200, {"ok": True, "playlists": items})
            return

        super().do_GET()

    def do_POST(self) -> None:
        path_only = urllib.parse.unquote(self.path.split("?", 1)[0])
        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            self._send_json(400, {"ok": False, "error": "Invalid Content-Length"})
            return
        if length <= 0 or length > MAX_BODY_BYTES:
            self._send_json(400, {"ok": False, "error": "Invalid request body size"})
            return

        raw = self.rfile.read(length)
        try:
            data = json.loads(raw.decode("utf-8"))
        except Exception:
            self._send_json(400, {"ok": False, "error": "Malformed JSON payload"})
            return

        if path_only == "/api/config":
            cfg = save_config(data)
            self._send_json(200, {"ok": True, "config": cfg})
            return

        if path_only == "/api/mine":
            raw_input = str(data.get("input", "")).strip()
            host = str(data.get("host", "all")).strip().lower() or "all"
            scope = str(data.get("scope", "all")).strip().lower() or "all"
            sort = str(data.get("sort", "score")).strip().lower() or "score"
            if not raw_input:
                self._send_json(400, {"ok": False, "error": "Input query or URLs is empty"})
                return
            payload = mine_or_search(raw_input, host_filter=host, sort_mode=sort, auto_probe_top=4, config=load_config(), scope=scope)
            self._send_json(200, payload)
            return

        if path_only == "/api/playlists":
            slug = sanitize_slug(str(data.get("slug", "")))
            m3u8_content = str(data.get("m3u8", ""))
            if not m3u8_content.strip():
                self._send_json(400, {"ok": False, "error": "Playlist content is empty"})
                return
            PLAYLISTS_DIR.mkdir(exist_ok=True)
            m3u8_path = (PLAYLISTS_DIR / f"{slug}.m3u8").resolve()
            if not m3u8_path.is_relative_to(PLAYLISTS_DIR.resolve()):
                self._send_json(400, {"ok": False, "error": "Invalid playlist slug"})
                return
            m3u8_path.write_text(m3u8_content, encoding="utf-8")
            self._send_json(
                200,
                {
                    "ok": True,
                    "slug": slug,
                    "m3u8_url": f"http://127.0.0.1:{self.server_port}/playlists/{slug}.m3u8",
                    "lan_m3u8_url": (
                        f"http://{self.lan_ip}:{self.server_port}/playlists/{slug}.m3u8"
                        if self.server_bind_host == "0.0.0.0"
                        else None
                    ),
                },
            )
            return

        self._send_json(404, {"ok": False, "error": "Unknown endpoint"})

    def do_DELETE(self) -> None:
        path_only = urllib.parse.unquote(self.path.split("?", 1)[0])
        if not path_only.startswith("/api/playlists/"):
            self._send_json(404, {"ok": False, "error": "Unknown endpoint"})
            return
        slug = sanitize_slug(path_only[len("/api/playlists/") :].strip("/"))
        PLAYLISTS_DIR.mkdir(exist_ok=True)
        removed = False
        target = (PLAYLISTS_DIR / f"{slug}.m3u8").resolve()
        if target.is_relative_to(PLAYLISTS_DIR.resolve()) and target.exists():
            target.unlink()
            removed = True
        self._send_json(200, {"ok": True, "removed": removed, "slug": slug})

    def _handle_stream_proxy(self, stream_id: str, head_only: bool, attachment: bool) -> None:
        entry = REGISTRY.get(stream_id)
        if not entry or entry.status != "ready" or not entry.direct_url:
            msg = b"Stream unavailable or expired; refresh search."
            self.send_response(404)
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.send_header("Content-Length", str(len(msg)))
            self.end_headers()
            if not head_only:
                self.wfile.write(msg)
            return

        req_hdrs = {"User-Agent": USER_AGENT, "Accept": "*/*"}
        req_hdrs.update(entry.headers)
        incoming_range = self.headers.get("Range")
        if incoming_range:
            req_hdrs["Range"] = incoming_range

        # SSRF guard: never let the proxy fetch a private / loopback / link-local
        # target even if a crafted entry somehow reached the registry.
        if not is_safe_public_url(entry.direct_url):
            msg = b"Blocked: upstream target is not a permitted public host."
            self.send_response(403)
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.send_header("Content-Length", str(len(msg)))
            self.end_headers()
            if not head_only:
                self.wfile.write(msg)
            return

        ctx = ssl.create_default_context()
        req = urllib.request.Request(entry.direct_url, headers=req_hdrs, method="HEAD" if head_only else "GET")
        try:
            with urllib.request.urlopen(req, timeout=20.0, context=ctx) as up:
                status = getattr(up, "status", 200)
                up_hdrs = {k.lower(): v for k, v in up.headers.items()}
                ct = entry.mime or up_hdrs.get("content-type", "application/octet-stream")
                fname = safe_filename(entry.filename or entry.title or f"{stream_id}{entry.ext}")

                self.send_response(status)
                self.send_header("Content-Type", ct)
                self.send_header("Accept-Ranges", up_hdrs.get("accept-ranges", "bytes"))
                if up_hdrs.get("content-length"):
                    self.send_header("Content-Length", up_hdrs["content-length"])
                if up_hdrs.get("content-range"):
                    self.send_header("Content-Range", up_hdrs["content-range"])
                disp = f'attachment; filename="{fname}"' if attachment else f'inline; filename="{fname}"'
                self.send_header("Content-Disposition", disp)
                self.end_headers()

                if head_only:
                    return
                while True:
                    chunk = up.read(PROXY_CHUNK_SIZE)
                    if not chunk:
                        break
                    self.wfile.write(chunk)
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError):
            pass
        except urllib.error.HTTPError as e:
            err = f"Upstream returned HTTP {e.code}".encode("utf-8")
            self.send_response(e.code if e.code in (403, 404, 416) else 502)
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.send_header("Content-Length", str(len(err)))
            self.end_headers()
            if not head_only:
                self.wfile.write(err)
        except Exception:
            # Generic message only — do not leak upstream URL or exception
            # internals to the client.
            err = b"Proxy error contacting upstream host."
            self.send_response(502)
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.send_header("Content-Length", str(len(err)))
            self.end_headers()
            if not head_only:
                self.wfile.write(err)

    def log_message(self, format: str, *args) -> None:
        pass


def main() -> None:
    parser = argparse.ArgumentParser(description="VaultIndex Direct — Multi-host Scraper, Proxy & MediaInfo Server")
    parser.add_argument("--port", type=int, default=8780)
    parser.add_argument("--lan", action="store_true", help="Bind 0.0.0.0 so TVs/tablets/VLC on Wi-Fi can stream via LAN")
    parser.add_argument("--open", action="store_true", help="Automatically open the UI in the default browser once ready")
    args = parser.parse_args()

    bind_host = "0.0.0.0" if args.lan else "127.0.0.1"
    lan_ip = get_lan_ip()
    VaultDirectHandler.server_bind_host = bind_host
    VaultDirectHandler.server_port = args.port
    VaultDirectHandler.lan_ip = lan_ip

    http.server.ThreadingHTTPServer.allow_reuse_address = os.name != "nt"
    server = http.server.ThreadingHTTPServer((bind_host, args.port), VaultDirectHandler)
    server.daemon_threads = True
    local_url = f"http://127.0.0.1:{args.port}/"
    print(f"VaultIndex Direct listening on {local_url}")
    if args.lan:
        print(f"LAN access enabled: http://{lan_ip}:{args.port}/")

    if args.open:
        threading.Timer(0.25, lambda: webbrowser.open(local_url)).start()

    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopping VaultIndex Direct.")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
