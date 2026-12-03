"""Fast, zero-dependency HTTP Range binary MediaInfo inspector.

Reads only the header/tail bytes (typically 192 KB via Range requests) to parse:
- Matroska / WebM (EBML): Video resolution, FPS, codec; all Audio codecs, channels, sample rate, bit depth, lang; Subtitle tracks & lang; duration & bitrate
- MP4 / M4V / MOV (ISOBMFF): ftyp, moov/mvhd duration, Video/Audio/Text trak metadata (including tail-moov fallback)
- FLAC (fLaC STREAMINFO), RIFF/WAV, and MP3 ID3/frame headers
"""

from __future__ import annotations

import math
import ssl
import struct
import time
import urllib.error
import urllib.request
from typing import Any

USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
)

PROBE_CHUNK_BYTES = 196_608  # 192 KB header probe


MKV_CODEC_MAP = {
    "V_MPEGH/ISO/HEVC": "HEVC (H.265)",
    "V_MPEG4/ISO/AVC": "AVC (H.264)",
    "V_AV1": "AV1",
    "V_VP9": "VP9",
    "V_VP8": "VP8",
    "V_MPEG4/ISO/ASP": "MPEG-4 ASP",
    "V_MPEG2": "MPEG-2 Video",
    "V_MS/VFW/FOURCC": "VFW Video",
    "A_TRUEHD": "Dolby TrueHD / Atmos",
    "A_MLP": "MLP Lossless",
    "A_EAC3": "Dolby Digital Plus (E-AC-3)",
    "A_AC3": "Dolby Digital (AC-3)",
    "A_DTS": "DTS",
    "A_DTS/EXPRESS": "DTS Express",
    "A_DTS/LOSSLESS": "DTS-HD Master Audio",
    "A_FLAC": "FLAC",
    "A_AAC": "AAC",
    "A_AAC/MPEG4/LC": "AAC-LC",
    "A_AAC/MPEG4/LC/SBR": "HE-AAC",
    "A_OPUS": "Opus",
    "A_VORBIS": "Vorbis",
    "A_MPEG/L3": "MP3",
    "A_PCM/INT/LIT": "PCM",
    "S_TEXT/UTF8": "UTF-8 (SRT)",
    "S_TEXT/ASS": "ASS",
    "S_TEXT/SSA": "SSA",
    "S_HDMV/PGS": "PGS (Blu-ray)",
    "S_VOBSUB": "VobSub",
    "S_TEXT/WEBVTT": "WebVTT",
}

MP4_CODEC_MAP = {
    "avc1": "AVC (H.264)",
    "avc3": "AVC (H.264)",
    "hvc1": "HEVC (H.265)",
    "hev1": "HEVC (H.265)",
    "dvh1": "Dolby Vision (HEVC)",
    "dvhe": "Dolby Vision (HEVC)",
    "av01": "AV1",
    "vp09": "VP9",
    "mp4v": "MPEG-4 Visual",
    "mp4a": "AAC",
    "ac-3": "Dolby Digital (AC-3)",
    "ec-3": "Dolby Digital Plus (E-AC-3)",
    "mlpa": "Dolby TrueHD / Atmos",
    "dtsc": "DTS",
    "dtsh": "DTS-HD",
    "dtsl": "DTS-HD MA",
    "dtse": "DTS Express",
    "Opus": "Opus",
    "fLaC": "FLAC",
    "alac": "ALAC",
    "lpcm": "LPCM",
    "tx3g": "Timed Text (3GPP)",
    "wvtt": "WebVTT",
}


def format_bytes(size: int | None) -> str:
    if not size or size <= 0:
        return "Unknown"
    units = ["B", "KB", "MB", "GB", "TB"]
    val = float(size)
    idx = 0
    while val >= 1024.0 and idx < len(units) - 1:
        val /= 1024.0
        idx += 1
    return f"{val:.2f} {units[idx]}" if idx >= 2 else f"{val:.0f} {units[idx]}"


def format_duration(seconds: float | None) -> str:
    if not seconds or seconds <= 0 or math.isnan(seconds):
        return ""
    total = int(round(seconds))
    h, rem = divmod(total, 3600)
    m, s = divmod(rem, 60)
    return f"{h:d}:{m:02d}:{s:02d}" if h > 0 else f"{m:d}:{s:02d}"


def format_bitrate(bps: float | None) -> str:
    if not bps or bps <= 0:
        return ""
    if bps >= 1_000_000:
        return f"{bps / 1_000_000:.2f} Mbps"
    return f"{bps / 1_000:.0f} kb/s"


def _fetch_range(
    url: str,
    start: int,
    end: int,
    headers: dict[str, str] | None = None,
    timeout: float = 10.0,
) -> tuple[bytes, int, int | None, dict[str, str]]:
    req_headers = {
        "User-Agent": USER_AGENT,
        "Range": f"bytes={start}-{end}",
        "Accept": "*/*",
    }
    if headers:
        req_headers.update(headers)
    ctx = ssl.create_default_context()
    req = urllib.request.Request(url, headers=req_headers, method="GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout, context=ctx) as resp:
            status = getattr(resp, "status", 200)
            resp_headers = {k.lower(): v for k, v in resp.headers.items()}
            total_size = _parse_total_size(resp_headers, status)
            # Only read at most (end - start + 1) even if server ignored Range and returned 200
            max_read = (end - start + 1) if status == 206 else min(PROBE_CHUNK_BYTES, max(16_384, end - start + 1))
            data = resp.read(max_read)
            return data, status, total_size, resp_headers
    except urllib.error.HTTPError as e:
        if e.code == 416:
            return b"", 416, None, {}
        raise


def _parse_total_size(headers: dict[str, str], status: int) -> int | None:
    cr = headers.get("content-range", "")
    if "/" in cr:
        tail = cr.rsplit("/", 1)[-1].strip()
        if tail.isdigit():
            return int(tail)
    cl = headers.get("content-length", "")
    if status == 200 and cl.isdigit():
        return int(cl)
    return None


# ---------------------------------------------------------------------------
# Matroska / WebM (EBML) parser
# ---------------------------------------------------------------------------

def _read_ebml_id(buf: bytes, pos: int) -> tuple[int, int] | tuple[None, int]:
    if pos >= len(buf):
        return None, pos
    first = buf[pos]
    if first == 0:
        return None, pos
    mask = 0x80
    length = 1
    while length <= 4 and not (first & mask):
        mask >>= 1
        length += 1
    if length > 4 or pos + length > len(buf):
        return None, pos
    val = int.from_bytes(buf[pos : pos + length], "big")
    return val, pos + length


def _read_ebml_size(buf: bytes, pos: int) -> tuple[int | None, int, bool]:
    if pos >= len(buf):
        return None, pos, False
    first = buf[pos]
    if first == 0:
        return None, pos, False
    mask = 0x80
    length = 1
    while length <= 8 and not (first & mask):
        mask >>= 1
        length += 1
    if length > 8 or pos + length > len(buf):
        return None, pos, False
    raw = int.from_bytes(buf[pos : pos + length], "big")
    data_mask = (1 << (7 * length)) - 1
    val = raw & data_mask
    if val == data_mask:
        return None, pos + length, True  # Unknown size
    return val, pos + length, True


def _decode_uint(data: bytes) -> int:
    return int.from_bytes(data, "big") if data else 0


def _decode_float(data: bytes) -> float:
    if len(data) == 4:
        return struct.unpack(">f", data)[0]
    if len(data) == 8:
        return struct.unpack(">d", data)[0]
    return 0.0


def _decode_text(data: bytes) -> str:
    return data.rstrip(b"\x00").decode("utf-8", "ignore").strip()


def _parse_ebml(buf: bytes) -> dict[str, Any]:
    info: dict[str, Any] = {
        "container": "Matroska / WebM",
        "doctype": "",
        "duration_sec": None,
        "muxing_app": "",
        "writing_app": "",
        "title": "",
        "video": [],
        "audio": [],
        "text": [],
    }
    timecode_scale = 1_000_000
    raw_duration = None

    def walk(start: int, end: int, parent_id: int | None) -> None:
        nonlocal timecode_scale, raw_duration
        pos = start
        limit = min(end, len(buf))
        while pos < limit:
            eid, p1 = _read_ebml_id(buf, pos)
            if eid is None:
                break
            esize, p2, ok = _read_ebml_size(buf, p1)
            if not ok:
                break
            child_end = limit if esize is None else min(limit, p2 + esize)

            if eid == 0x1A45DFA3:  # EBML header
                walk(p2, child_end, eid)
            elif eid == 0x4282 and parent_id == 0x1A45DFA3:  # DocType
                dt = _decode_text(buf[p2:child_end]).lower()
                info["doctype"] = dt
                info["container"] = "WebM" if dt == "webm" else "Matroska (MKV)"
            elif eid == 0x18538067:  # Segment
                walk(p2, child_end, eid)
                return
            elif eid == 0x1F43B675:  # Cluster -> stop before frames
                return
            elif eid == 0x1549A966:  # Info
                walk(p2, child_end, eid)
            elif eid == 0x2AD7B1 and parent_id == 0x1549A966:
                val = _decode_uint(buf[p2:child_end])
                if val > 0:
                    timecode_scale = val
            elif eid == 0x4489 and parent_id == 0x1549A966:
                raw_duration = _decode_float(buf[p2:child_end])
            elif eid == 0x7BA9 and parent_id == 0x1549A966:
                info["title"] = _decode_text(buf[p2:child_end])
            elif eid == 0x4D80 and parent_id == 0x1549A966:
                info["muxing_app"] = _decode_text(buf[p2:child_end])
            elif eid == 0x5741 and parent_id == 0x1549A966:
                info["writing_app"] = _decode_text(buf[p2:child_end])
            elif eid == 0x1654AE6B:  # Tracks
                walk(p2, child_end, eid)
            elif eid == 0xAE and parent_id == 0x1654AE6B:  # TrackEntry
                track = _parse_mkv_track(buf, p2, child_end)
                ttype = track.get("type")
                if ttype == 1:
                    info["video"].append(track)
                elif ttype == 2:
                    info["audio"].append(track)
                elif ttype == 17:
                    info["text"].append(track)

            if esize is None or child_end <= pos:
                break
            pos = child_end

    walk(0, len(buf), None)
    if raw_duration and raw_duration > 0:
        info["duration_sec"] = (raw_duration * timecode_scale) / 1_000_000_000.0
    return info


def _parse_mkv_track(buf: bytes, start: int, end: int) -> dict[str, Any]:
    tr: dict[str, Any] = {"language": "und"}
    pos = start
    while pos < end:
        eid, p1 = _read_ebml_id(buf, pos)
        if eid is None:
            break
        esize, p2, ok = _read_ebml_size(buf, p1)
        if not ok:
            break
        child_end = end if esize is None else min(end, p2 + esize)
        payload = buf[p2:child_end]

        if eid == 0xD7:
            tr["number"] = _decode_uint(payload)
        elif eid == 0x83:
            tr["type"] = _decode_uint(payload)
        elif eid == 0x536E:
            tr["name"] = _decode_text(payload)
        elif eid == 0x22B59C:
            tr["language"] = _decode_text(payload) or "und"
        elif eid == 0x22B59D:
            tr["language"] = _decode_text(payload) or tr.get("language", "und")
        elif eid == 0x86:
            cid = _decode_text(payload)
            tr["codec_id"] = cid
            tr["codec"] = MKV_CODEC_MAP.get(cid, cid)
        elif eid == 0x258688:
            tr["codec_name"] = _decode_text(payload)
        elif eid == 0x23E383:
            ns = _decode_uint(payload)
            if ns > 0:
                tr["fps"] = round(1_000_000_000.0 / ns, 3)
        elif eid == 0xE0:  # Video
            vpos = p2
            while vpos < child_end:
                veid, vp1 = _read_ebml_id(buf, vpos)
                if veid is None:
                    break
                vesize, vp2, vok = _read_ebml_size(buf, vp1)
                if not vok:
                    break
                vc_end = child_end if vesize is None else min(child_end, vp2 + vesize)
                vp = buf[vp2:vc_end]
                if veid == 0xB0:
                    tr["width"] = _decode_uint(vp)
                elif veid == 0xBA:
                    tr["height"] = _decode_uint(vp)
                elif veid == 0x54B0:
                    tr["display_width"] = _decode_uint(vp)
                elif veid == 0x54BA:
                    tr["display_height"] = _decode_uint(vp)
                if vesize is None or vc_end <= vpos:
                    break
                vpos = vc_end
        elif eid == 0xE1:  # Audio
            apos = p2
            while apos < child_end:
                aeid, ap1 = _read_ebml_id(buf, apos)
                if aeid is None:
                    break
                aesize, ap2, aok = _read_ebml_size(buf, ap1)
                if not aok:
                    break
                ac_end = child_end if aesize is None else min(child_end, ap2 + aesize)
                ap = buf[ap2:ac_end]
                if aeid == 0xB5:
                    tr["sample_rate"] = int(round(_decode_float(ap)))
                elif aeid == 0x78B5:
                    tr["output_sample_rate"] = int(round(_decode_float(ap)))
                elif aeid == 0x9F:
                    tr["channels"] = _decode_uint(ap)
                elif aeid == 0x6264:
                    tr["bit_depth"] = _decode_uint(ap)
                if aesize is None or ac_end <= apos:
                    break
                apos = ac_end

        if esize is None or child_end <= pos:
            break
        pos = child_end
    return tr


# ---------------------------------------------------------------------------
# MP4 / M4V / MOV (ISOBMFF) parser
# ---------------------------------------------------------------------------

def _iter_boxes(buf: bytes, start: int, end: int):
    pos = start
    limit = min(end, len(buf))
    while pos + 8 <= limit:
        size = struct.unpack(">I", buf[pos : pos + 4])[0]
        btype = buf[pos + 4 : pos + 8].decode("latin1", "ignore")
        hdr = 8
        if size == 1:
            if pos + 16 > limit:
                break
            size = struct.unpack(">Q", buf[pos + 8 : pos + 16])[0]
            hdr = 16
        elif size == 0:
            size = limit - pos
        if size < hdr:
            break
        box_end = min(limit, pos + size)
        yield btype, pos + hdr, box_end
        if pos + size > limit:
            break
        pos += size


def _parse_iso639(code: int) -> str:
    if code == 0:
        return "und"
    chars = [((code >> 10) & 0x1F) + 0x60, ((code >> 5) & 0x1F) + 0x60, (code & 0x1F) + 0x60]
    if all(97 <= c <= 122 for c in chars):
        return "".join(chr(c) for c in chars)
    return "und"


def _parse_mp4_moov(buf: bytes, moov_start: int, moov_end: int) -> dict[str, Any]:
    out: dict[str, Any] = {
        "container": "MPEG-4 (MP4)",
        "duration_sec": None,
        "video": [],
        "audio": [],
        "text": [],
    }
    for btype, s, e in _iter_boxes(buf, moov_start, moov_end):
        if btype == "mvhd" and s + 20 <= e:
            ver = buf[s]
            if ver == 0 and s + 20 <= e:
                ts, dur = struct.unpack(">II", buf[s + 12 : s + 20])
                if ts > 0:
                    out["duration_sec"] = dur / float(ts)
            elif ver == 1 and s + 32 <= e:
                ts = struct.unpack(">I", buf[s + 20 : s + 24])[0]
                dur = struct.unpack(">Q", buf[s + 24 : s + 32])[0]
                if ts > 0:
                    out["duration_sec"] = dur / float(ts)
        elif btype == "trak":
            _parse_mp4_trak(buf, s, e, out)
    return out


def _parse_mp4_trak(buf: bytes, start: int, end: int, out: dict[str, Any]) -> None:
    handler = ""
    lang = "und"
    tk_w = 0
    tk_h = 0
    track_dur = None
    stsd_info: dict[str, Any] = {}

    def walk_trak(s: int, e: int) -> None:
        nonlocal handler, lang, tk_w, tk_h, track_dur, stsd_info
        for btype, bs, be in _iter_boxes(buf, s, e):
            if btype in ("mdia", "minf", "stbl"):
                walk_trak(bs, be)
            elif btype == "tkhd" and bs + 84 <= be:
                ver = buf[bs]
                if ver == 0 and bs + 84 <= be:
                    tk_w = struct.unpack(">I", buf[bs + 76 : bs + 80])[0] >> 16
                    tk_h = struct.unpack(">I", buf[bs + 80 : bs + 84])[0] >> 16
                elif ver == 1 and bs + 96 <= be:
                    tk_w = struct.unpack(">I", buf[bs + 88 : bs + 92])[0] >> 16
                    tk_h = struct.unpack(">I", buf[bs + 92 : bs + 96])[0] >> 16
            elif btype == "mdhd" and bs + 24 <= be:
                ver = buf[bs]
                if ver == 0 and bs + 22 <= be:
                    ts, dur = struct.unpack(">II", buf[bs + 12 : bs + 20])
                    if ts > 0:
                        track_dur = dur / float(ts)
                    lang_raw = struct.unpack(">H", buf[bs + 20 : bs + 22])[0]
                    lang = _parse_iso639(lang_raw)
                elif ver == 1 and bs + 34 <= be:
                    ts = struct.unpack(">I", buf[bs + 20 : bs + 24])[0]
                    dur = struct.unpack(">Q", buf[bs + 24 : bs + 32])[0]
                    if ts > 0:
                        track_dur = dur / float(ts)
                    lang_raw = struct.unpack(">H", buf[bs + 32 : bs + 34])[0]
                    lang = _parse_iso639(lang_raw)
            elif btype == "hdlr" and bs + 12 <= be:
                handler = buf[bs + 8 : bs + 12].decode("latin1", "ignore")
            elif btype == "stsd" and bs + 16 <= be:
                entry_s = bs + 8
                if entry_s + 8 <= be:
                    esize = struct.unpack(">I", buf[entry_s : entry_s + 4])[0]
                    fourcc = buf[entry_s + 4 : entry_s + 8].decode("latin1", "ignore")
                    stsd_info["codec_id"] = fourcc
                    stsd_info["codec"] = MP4_CODEC_MAP.get(fourcc, fourcc)
                    payload_s = entry_s + 8
                    if payload_s + 28 <= be and esize >= 36:
                        # Video SampleEntry width/height at +24/+26 after 8-byte box hdr
                        w = struct.unpack(">H", buf[payload_s + 24 : payload_s + 26])[0]
                        h = struct.unpack(">H", buf[payload_s + 26 : payload_s + 28])[0]
                        stsd_info["v_width"] = w
                        stsd_info["v_height"] = h
                        # Audio SampleEntry channels/bits/sr at +16/+18/+24
                        ch = struct.unpack(">H", buf[payload_s + 16 : payload_s + 18])[0]
                        bd = struct.unpack(">H", buf[payload_s + 18 : payload_s + 20])[0]
                        sr = struct.unpack(">H", buf[payload_s + 24 : payload_s + 26])[0]
                        stsd_info["channels"] = ch
                        stsd_info["bit_depth"] = bd
                        stsd_info["sample_rate"] = sr

    walk_trak(start, end)
    if handler == "vide":
        out["video"].append(
            {
                "codec": stsd_info.get("codec", "Video"),
                "codec_id": stsd_info.get("codec_id", ""),
                "width": stsd_info.get("v_width") or tk_w,
                "height": stsd_info.get("v_height") or tk_h,
                "language": lang,
                "duration_sec": track_dur,
            }
        )
    elif handler == "soun":
        out["audio"].append(
            {
                "codec": stsd_info.get("codec", "Audio"),
                "codec_id": stsd_info.get("codec_id", ""),
                "channels": stsd_info.get("channels", 2),
                "sample_rate": stsd_info.get("sample_rate", 0),
                "bit_depth": stsd_info.get("bit_depth", 0),
                "language": lang,
            }
        )
    elif handler in ("sbtl", "subt", "text"):
        out["text"].append(
            {
                "codec": stsd_info.get("codec", handler.upper()),
                "codec_id": stsd_info.get("codec_id", ""),
                "language": lang,
            }
        )


def _parse_flac(buf: bytes) -> dict[str, Any] | None:
    if not buf.startswith(b"fLaC") or len(buf) < 42:
        return None
    block_hdr = buf[4]
    if (block_hdr & 0x7F) != 0:
        return {"container": "FLAC", "video": [], "audio": [{"codec": "FLAC"}], "text": []}
    val = int.from_bytes(buf[18:26], "big")
    sr = (val >> 44) & 0xFFFFF
    ch = ((val >> 41) & 0x7) + 1
    bd = ((val >> 36) & 0x1F) + 1
    samples = val & 0xFFFFFFFFF
    dur = (samples / float(sr)) if sr > 0 and samples > 0 else None
    return {
        "container": "FLAC Audio",
        "duration_sec": dur,
        "video": [],
        "audio": [
            {
                "codec": "FLAC Lossless",
                "channels": ch,
                "sample_rate": sr,
                "bit_depth": bd,
                "language": "und",
            }
        ],
        "text": [],
    }


def _parse_wav(buf: bytes) -> dict[str, Any] | None:
    if len(buf) < 44 or not buf.startswith(b"RIFF") or buf[8:12] != b"WAVE":
        return None
    pos = 12
    while pos + 8 <= len(buf):
        cid = buf[pos : pos + 4]
        csz = struct.unpack("<I", buf[pos + 4 : pos + 8])[0]
        if cid == b"fmt " and pos + 24 <= len(buf):
            fmt_tag, ch, sr, byte_rate, _, bd = struct.unpack("<HHIIHH", buf[pos + 8 : pos + 24])
            return {
                "container": "WAV / RIFF",
                "duration_sec": None,
                "byte_rate": byte_rate,
                "video": [],
                "audio": [
                    {
                        "codec": "PCM" if fmt_tag == 1 else f"WAVE (0x{fmt_tag:x})",
                        "channels": ch,
                        "sample_rate": sr,
                        "bit_depth": bd,
                        "language": "und",
                    }
                ],
                "text": [],
            }
        pos += 8 + csz + (csz & 1)
    return None


def _channel_label(ch: int | None) -> str:
    if not ch or ch <= 0:
        return ""
    if ch == 1:
        return "Mono (1.0)"
    if ch == 2:
        return "Stereo (2.0)"
    if ch == 6:
        return "5.1 (6 ch)"
    if ch == 8:
        return "7.1 (8 ch)"
    return f"{ch} ch"


def format_mediainfo_report(meta: dict[str, Any]) -> str:
    lines: list[str] = ["General"]
    if meta.get("filename"):
        lines.append(f"  Complete name        : {meta['filename']}")
    lines.append(f"  Format               : {meta.get('container') or 'Unknown'}")
    if meta.get("size_bytes"):
        lines.append(f"  File size            : {format_bytes(meta['size_bytes'])} ({meta['size_bytes']:,} B)")
    if meta.get("duration_sec"):
        lines.append(f"  Duration             : {format_duration(meta['duration_sec'])}")
    if meta.get("overall_bitrate_bps"):
        lines.append(f"  Overall bit rate     : {format_bitrate(meta['overall_bitrate_bps'])}")
    lines.append(f"  HTTP Range seeking   : {'Supported (206)' if meta.get('range_supported') else 'Limited / No 206'}")
    if meta.get("title"):
        lines.append(f"  Title                : {meta['title']}")
    if meta.get("writing_app"):
        lines.append(f"  Writing application  : {meta['writing_app']}")

    for idx, v in enumerate(meta.get("video", []), start=1):
        lines.append("")
        lines.append(f"Video #{idx}")
        lines.append(f"  Format               : {v.get('codec', 'Unknown')}")
        if v.get("width") and v.get("height"):
            lines.append(f"  Resolution           : {v['width']} × {v['height']}")
        if v.get("fps"):
            lines.append(f"  Frame rate           : {v['fps']} FPS")
        if v.get("language") and v["language"] != "und":
            lines.append(f"  Language             : {v['language']}")

    for idx, a in enumerate(meta.get("audio", []), start=1):
        lines.append("")
        lines.append(f"Audio #{idx}")
        lines.append(f"  Format               : {a.get('codec', 'Unknown')}")
        if a.get("channels"):
            lines.append(f"  Channel(s)           : {_channel_label(a['channels'])}")
        if a.get("sample_rate"):
            lines.append(f"  Sampling rate        : {a['sample_rate'] / 1000.0:g} kHz")
        if a.get("bit_depth"):
            lines.append(f"  Bit depth            : {a['bit_depth']} bits")
        if a.get("language") and a["language"] != "und":
            lines.append(f"  Language             : {a['language']}")
        if a.get("name"):
            lines.append(f"  Title                : {a['name']}")

    for idx, t in enumerate(meta.get("text", []), start=1):
        lines.append("")
        lines.append(f"Text / Subtitle #{idx}")
        lines.append(f"  Format               : {t.get('codec', 'Subtitle')}")
        if t.get("language") and t["language"] != "und":
            lines.append(f"  Language             : {t['language']}")
        if t.get("name"):
            lines.append(f"  Title                : {t['name']}")

    return "\n".join(lines)


def probe_media_url(
    url: str,
    filename: str = "",
    known_size: int | None = None,
    headers: dict[str, str] | None = None,
) -> dict[str, Any]:
    t0 = time.perf_counter()
    data, status, total_size, resp_headers = _fetch_range(url, 0, PROBE_CHUNK_BYTES - 1, headers=headers)
    size_bytes = total_size or known_size
    bytes_read = len(data)
    parsed: dict[str, Any] = {
        "container": resp_headers.get("content-type", "Binary Stream").split(";")[0],
        "duration_sec": None,
        "video": [],
        "audio": [],
        "text": [],
    }

    if data.startswith(b"\x1a\x45\xdf\xa3"):
        parsed = _parse_ebml(data)
    elif len(data) >= 12 and data[4:8] == b"ftyp":
        parsed = {"container": "MPEG-4 (MP4)", "duration_sec": None, "video": [], "audio": [], "text": []}
        moov_found = False
        for btype, bs, be in _iter_boxes(data, 0, len(data)):
            if btype == "moov":
                moov_found = True
                parsed = _parse_mp4_moov(data, bs, be)
                break
        if not moov_found and size_bytes and size_bytes > PROBE_CHUNK_BYTES and status == 206:
            tail_start = max(0, size_bytes - PROBE_CHUNK_BYTES)
            tail_data, _, _, _ = _fetch_range(url, tail_start, size_bytes - 1, headers=headers)
            bytes_read += len(tail_data)
            idx = tail_data.find(b"moov")
            if idx >= 4:
                box_sz = struct.unpack(">I", tail_data[idx - 4 : idx])[0]
                moov_end = min(len(tail_data), (idx - 4) + box_sz)
                parsed = _parse_mp4_moov(tail_data, idx + 4, moov_end)
    elif data.startswith(b"fLaC"):
        parsed = _parse_flac(data) or parsed
    elif data.startswith(b"RIFF") and len(data) >= 12 and data[8:12] == b"WAVE":
        parsed = _parse_wav(data) or parsed
        if parsed.get("byte_rate") and size_bytes and not parsed.get("duration_sec"):
            parsed["duration_sec"] = max(0.0, (size_bytes - 44) / float(parsed["byte_rate"]))
    elif data.startswith(b"ID3") or (len(data) >= 2 and data[0] == 0xFF and (data[1] & 0xE0) == 0xE0):
        parsed = {"container": "MP3 Audio", "duration_sec": None, "video": [], "audio": [{"codec": "MPEG Audio (MP3)"}], "text": []}

    dur = parsed.get("duration_sec")
    overall_bps = (size_bytes * 8.0 / dur) if (size_bytes and dur and dur > 0) else None
    probe_ms = int(round((time.perf_counter() - t0) * 1000))

    summary_chips: list[str] = []
    if parsed.get("video"):
        v0 = parsed["video"][0]
        if v0.get("width") and v0.get("height"):
            summary_chips.append(f"{v0['width']}×{v0['height']}")
        if v0.get("codec"):
            summary_chips.append(v0["codec"])
    if parsed.get("audio"):
        a0 = parsed["audio"][0]
        lbl = a0.get("codec", "Audio")
        if a0.get("channels"):
            lbl = f"{lbl} {_channel_label(a0['channels'])}"
        summary_chips.append(lbl)
        if len(parsed["audio"]) > 1:
            summary_chips.append(f"+{len(parsed['audio']) - 1} audio")
    if parsed.get("text"):
        summary_chips.append(f"{len(parsed['text'])} sub(s)")

    result = {
        "ok": True,
        "filename": filename,
        "container": parsed.get("container", "Stream"),
        "size_bytes": size_bytes,
        "size_label": format_bytes(size_bytes),
        "duration_sec": dur,
        "duration_label": format_duration(dur),
        "overall_bitrate_bps": overall_bps,
        "overall_bitrate_label": format_bitrate(overall_bps),
        "range_supported": status == 206,
        "title": parsed.get("title", ""),
        "writing_app": parsed.get("writing_app", ""),
        "video": parsed.get("video", []),
        "audio": parsed.get("audio", []),
        "text": parsed.get("text", []),
        "summary_chips": summary_chips,
        "probe_ms": probe_ms,
        "probe_bytes": bytes_read,
    }
    result["raw_text"] = format_mediainfo_report(result)
    return result
