#!/usr/bin/env python3
"""Lightweight local server for VaultIndex static assets and live M3U/M3U8 playlist links."""

from __future__ import annotations

import argparse
import http.server
import json
import re
import socket
from pathlib import Path
from urllib.parse import unquote

ROOT = Path(__file__).resolve().parent
PLAYLISTS_DIR = ROOT / "playlists"
SLUG_RE = re.compile(r"^[a-z0-9][a-z0-9_-]{0,79}$")
MAX_BODY_BYTES = 2 * 1024 * 1024  # 2 MB cap


def get_lan_ip() -> str:
    """Best-effort local LAN IP discovery without external traffic."""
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
        slug = "vault-playlist"
    slug = slug[:80]
    if not SLUG_RE.match(slug):
        slug = "vault-playlist"
    return slug


class VaultHandler(http.server.SimpleHTTPRequestHandler):
    server_bind = "127.0.0.1"
    server_port = 8765
    lan_ip = "127.0.0.1"

    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(ROOT), **kwargs)

    def end_headers(self) -> None:
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        super().end_headers()

    def guess_type(self, path: str) -> str:
        lower = path.lower()
        if lower.endswith(".m3u8"):
            return "application/vnd.apple.mpegurl; charset=utf-8"
        if lower.endswith(".m3u"):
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
        self.end_headers()

    def do_GET(self) -> None:
        path_only = unquote(self.path.split("?", 1)[0])
        if path_only == "/api/health":
            self._send_json(
                200,
                {
                    "ok": True,
                    "bind": self.server_bind,
                    "port": self.server_port,
                    "lan_ip": self.lan_ip,
                    "lan_enabled": self.server_bind == "0.0.0.0",
                },
            )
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
                        "m3u_url": f"http://127.0.0.1:{self.server_port}/playlists/{slug}.m3u",
                        "lan_m3u8_url": (
                            f"http://{self.lan_ip}:{self.server_port}/playlists/{slug}.m3u8"
                            if self.server_bind == "0.0.0.0"
                            else None
                        ),
                    }
                )
            self._send_json(200, {"ok": True, "playlists": items})
            return

        super().do_GET()

    def do_POST(self) -> None:
        path_only = unquote(self.path.split("?", 1)[0])
        if path_only != "/api/playlists":
            self._send_json(404, {"ok": False, "error": "Unknown API endpoint"})
            return

        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            self._send_json(400, {"ok": False, "error": "Invalid Content-Length"})
            return

        if length <= 0 or length > MAX_BODY_BYTES:
            self._send_json(400, {"ok": False, "error": "Invalid request size"})
            return

        raw = self.rfile.read(length)
        try:
            data = json.loads(raw.decode("utf-8"))
        except Exception:
            self._send_json(400, {"ok": False, "error": "Malformed JSON payload"})
            return

        slug = sanitize_slug(str(data.get("slug", "")))
        m3u8_content = str(data.get("m3u8", ""))
        m3u_content = str(data.get("m3u", ""))
        if not m3u8_content.strip():
            self._send_json(400, {"ok": False, "error": "Playlist content is empty"})
            return

        PLAYLISTS_DIR.mkdir(exist_ok=True)
        m3u8_path = (PLAYLISTS_DIR / f"{slug}.m3u8").resolve()
        m3u_path = (PLAYLISTS_DIR / f"{slug}.m3u").resolve()
        if not m3u8_path.is_relative_to(PLAYLISTS_DIR.resolve()):
            self._send_json(400, {"ok": False, "error": "Invalid playlist slug"})
            return

        m3u8_path.write_text(m3u8_content, encoding="utf-8")
        if m3u_content.strip():
            m3u_path.write_text(m3u_content, encoding="utf-8")

        self._send_json(
            200,
            {
                "ok": True,
                "slug": slug,
                "m3u8_url": f"http://127.0.0.1:{self.server_port}/playlists/{slug}.m3u8",
                "m3u_url": f"http://127.0.0.1:{self.server_port}/playlists/{slug}.m3u",
                "lan_m3u8_url": (
                    f"http://{self.lan_ip}:{self.server_port}/playlists/{slug}.m3u8"
                    if self.server_bind == "0.0.0.0"
                    else None
                ),
            },
        )

    def do_DELETE(self) -> None:
        path_only = unquote(self.path.split("?", 1)[0])
        if not path_only.startswith("/api/playlists/"):
            self._send_json(404, {"ok": False, "error": "Unknown endpoint"})
            return
        raw_slug = path_only[len("/api/playlists/") :].strip("/")
        slug = sanitize_slug(raw_slug)
        PLAYLISTS_DIR.mkdir(exist_ok=True)
        removed = False
        for ext in (".m3u8", ".m3u"):
            target = (PLAYLISTS_DIR / f"{slug}{ext}").resolve()
            if target.is_relative_to(PLAYLISTS_DIR.resolve()) and target.exists():
                target.unlink()
                removed = True
        self._send_json(200, {"ok": True, "removed": removed, "slug": slug})

    def log_message(self, format: str, *args) -> None:
        pass


def main() -> None:
    parser = argparse.ArgumentParser(description="VaultIndex local HTTP & M3U8 playlist server")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--lan", action="store_true", help="Bind 0.0.0.0 so Kodi/VLC on LAN devices can fetch playlists")
    args = parser.parse_args()

    bind_host = "0.0.0.0" if args.lan else "127.0.0.1"
    lan_ip = get_lan_ip()
    VaultHandler.server_bind = bind_host
    VaultHandler.server_port = args.port
    VaultHandler.lan_ip = lan_ip

    server = http.server.ThreadingHTTPServer((bind_host, args.port), VaultHandler)
    print(f"VaultIndex running at http://127.0.0.1:{args.port}/")
    if args.lan:
        print(f"LAN playlist base: http://{lan_ip}:{args.port}/playlists/<slug>.m3u8")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopping VaultIndex server.")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
