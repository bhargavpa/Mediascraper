"""Unit and live integration tests for VaultIndex Direct."""

from __future__ import annotations

import http.server
import json
import struct
import threading
import unittest
import urllib.request

import mediainfo_probe as mp
import resolvers as res
import server as srv


def _ebml_el(eid_bytes: bytes, payload: bytes) -> bytes:
    sz = len(payload)
    if sz < 127:
        vint = bytes([0x80 | sz])
    else:
        vint = bytes([0x40 | ((sz >> 8) & 0x3F), sz & 0xFF])
    return eid_bytes + vint + payload


class MediaInfoParserTests(unittest.TestCase):
    def test_ebml_mkv_parsing(self) -> None:
        info = _ebml_el(
            b"\x15\x49\xa9\x66",
            _ebml_el(b"\x2a\xd7\xb1", struct.pack(">I", 1_000_000))
            + _ebml_el(b"\x44\x89", struct.pack(">d", 125_500.0)),
        )
        vtrack = _ebml_el(
            b"\xae",
            _ebml_el(b"\x83", b"\x01")
            + _ebml_el(b"\x86", b"V_MPEGH/ISO/HEVC")
            + _ebml_el(b"\xe0", _ebml_el(b"\xb0", struct.pack(">H", 3840)) + _ebml_el(b"\xba", struct.pack(">H", 2160))),
        )
        atrack = _ebml_el(
            b"\xae",
            _ebml_el(b"\x83", b"\x02")
            + _ebml_el(b"\x86", b"A_TRUEHD")
            + _ebml_el(b"\x22\xb5\x9c", b"hin")
            + _ebml_el(b"\xe1", _ebml_el(b"\x9f", b"\x08") + _ebml_el(b"\xb5", struct.pack(">f", 48000.0))),
        )
        strack = _ebml_el(
            b"\xae",
            _ebml_el(b"\x83", b"\x11") + _ebml_el(b"\x86", b"S_TEXT/UTF8") + _ebml_el(b"\x22\xb5\x9c", b"eng"),
        )
        tracks = _ebml_el(b"\x16\x54\xae\x6b", vtrack + atrack + strack)
        hdr = _ebml_el(b"\x1a\x45\xdf\xa3", _ebml_el(b"\x42\x82", b"matroska"))
        seg = _ebml_el(b"\x18\x53\x80\x67", info + tracks)

        parsed = mp._parse_ebml(hdr + seg)
        self.assertEqual(parsed["container"], "Matroska (MKV)")
        self.assertAlmostEqual(parsed["duration_sec"], 125.5, places=1)
        self.assertEqual(parsed["video"][0]["width"], 3840)
        self.assertEqual(parsed["video"][0]["height"], 2160)
        self.assertIn("HEVC", parsed["video"][0]["codec"])
        self.assertEqual(parsed["audio"][0]["channels"], 8)
        self.assertEqual(parsed["audio"][0]["language"], "hin")
        self.assertEqual(parsed["text"][0]["codec"], "UTF-8 (SRT)")

    def test_flac_streaminfo_parsing(self) -> None:
        # 96000 Hz (0x17700), 2 ch (bits=1), 24 bit (bits=23), 9_600_000 samples (100 sec)
        packed = (96000 << 44) | ((2 - 1) << 41) | ((24 - 1) << 36) | 9_600_000
        buf = b"fLaC" + bytes([0x80, 0, 0, 34]) + b"\x00" * 10 + packed.to_bytes(8, "big") + b"\x00" * 16
        parsed = mp._parse_flac(buf)
        self.assertIsNotNone(parsed)
        self.assertEqual(parsed["audio"][0]["sample_rate"], 96000)
        self.assertEqual(parsed["audio"][0]["channels"], 2)
        self.assertEqual(parsed["audio"][0]["bit_depth"], 24)
        self.assertAlmostEqual(parsed["duration_sec"], 100.0, places=2)


class ResolverAndServerTests(unittest.TestCase):
    def test_host_detection_and_scoring(self) -> None:
        self.assertEqual(res.detect_host("https://pixeldrain.com/u/abc123"), "pixeldrain")
        self.assertEqual(res.detect_host("https://drive.google.com/file/d/xyz/view"), "gdrive")
        self.assertEqual(res.detect_host("https://www.mediafire.com/file/k1/movie.mkv/file"), "mediafire")
        self.assertEqual(res.detect_host("https://1drv.ms/v/s!abc"), "onedrive")
        self.assertEqual(res.detect_host("https://gofile.io/d/abc"), "gofile")

        entry = res.StreamEntry(
            id="",
            title="Test.Movie.2160p.HEVC.TrueHD.Atmos.mkv",
            filename="Test.Movie.2160p.HEVC.TrueHD.Atmos.mkv",
            host="pixeldrain",
            source_url="https://pixeldrain.com/u/1",
            direct_url="https://pixeldrain.com/api/file/1",
            size_bytes=5_000_000_000,
            ext=".mkv",
            badges=res._infer_badges("Test.Movie.2160p.HEVC.TrueHD.Atmos.mkv", ".mkv"),
        )
        sc = res.score_entry(entry, "test movie")
        self.assertGreater(sc["total"], 85.0)
        self.assertIn("4K UHD", entry.badges)
        self.assertIn("TrueHD", entry.badges)

    def test_ssrf_guard_blocks_private_and_allows_public(self) -> None:
        # Private / loopback / metadata targets must be blocked.
        self.assertFalse(res.is_safe_public_url("http://127.0.0.1/x"))
        self.assertFalse(res.is_safe_public_url("http://169.254.169.254/latest/meta-data"))
        self.assertFalse(res.is_safe_public_url("http://192.168.1.10/file.mkv"))
        self.assertFalse(res.is_safe_public_url("http://10.0.0.5/file.mp4"))
        self.assertFalse(res.is_safe_public_url("http://localhost:8780/x"))
        self.assertFalse(res.is_safe_public_url("file:///etc/passwd"))
        # Genuine public media hosts must be allowed.
        self.assertTrue(res.is_safe_public_url("https://pixeldrain.com/api/file/abc"))

    def test_public_web_site_query_covers_hosts(self) -> None:
        q = res._build_host_site_query("the matrix 1080p", "all")
        for needle in ("pixeldrain.com", "drive.google.com", "mediafire.com", "gofile.io"):
            self.assertIn(needle, q)
        self.assertIn("the matrix 1080p", q)
        # A named host filter narrows the site scope correctly.
        self.assertIn("site:pixeldrain.com", res._build_host_site_query("x", "pixeldrain"))
        # The zero-config discovery entry points exist and are callable.
        self.assertTrue(callable(res._search_public_web))
        self.assertTrue(callable(res._ddg_discover))

    def test_live_http_server_search_mediainfo_and_proxy(self) -> None:
        httpd = http.server.ThreadingHTTPServer(("127.0.0.1", 0), srv.VaultDirectHandler)
        port = httpd.server_address[1]
        srv.VaultDirectHandler.server_port = port
        t = threading.Thread(target=httpd.serve_forever, daemon=True)
        t.start()
        try:
            base = f"http://127.0.0.1:{port}"
            health = json.loads(urllib.request.urlopen(f"{base}/api/health", timeout=5).read().decode("utf-8"))
            self.assertTrue(health["ok"])

            html = urllib.request.urlopen(f"{base}/", timeout=5).read().decode("utf-8")
            self.assertIn("VaultIndex Direct", html)

            search = json.loads(urllib.request.urlopen(f"{base}/api/search?q=apollo+11&host=archive", timeout=20).read().decode("utf-8"))
            self.assertTrue(search["ok"])
            self.assertGreater(search["count"], 0)
            first = search["results"][0]
            print(f"LIVE_SEARCH count={search['count']} latency={search['latency_ms']}ms first={first['title']} ({first['ext']})")

            mi = json.loads(urllib.request.urlopen(f"{base}/api/mediainfo?id={first['id']}", timeout=15).read().decode("utf-8"))
            self.assertTrue(mi["ok"])
            print(f"LIVE_MEDIAINFO container={mi['container']} size={mi['size_label']} chips={mi['summary_chips']} probe_ms={mi['probe_ms']}")

            req = urllib.request.Request(f"{base}{first['proxy_url']}", headers={"Range": "bytes=0-1023"})
            with urllib.request.urlopen(req, timeout=15) as pr:
                chunk = pr.read()
                print(f"LIVE_PROXY status={pr.status} bytes={len(chunk)}")
                self.assertIn(pr.status, (200, 206))
                self.assertGreater(len(chunk), 0)
        finally:
            httpd.shutdown()
            httpd.server_close()


if __name__ == "__main__":
    unittest.main(verbosity=2)
