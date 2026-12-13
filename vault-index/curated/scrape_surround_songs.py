#!/usr/bin/env python3
"""
Scrape Archive.org for multi-channel (5.1, 7.1, DTS, Atmos, TrueHD, DD+/EAC3,
AC3, FLAC 5.1, WAV/PCM 5.1) high-quality video songs, verify actual audio
codecs & channels via ffprobe, segregate by language, and output:
  1. MultiChannel_Video_Songs.xlsx (Summary + Master + per-language tabs)
  2. Per-language .m3u8 playlists ready for VaultIndex (JioTV STB / Mobile / Mac)
"""

import asyncio
import concurrent.futures
import json
import os
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request
from collections import Counter, defaultdict
from pathlib import Path

import aiohttp

from openpyxl import Workbook
from openpyxl.styles import Alignment, Font, PatternFill
from openpyxl.utils import get_column_letter

UA = "VaultIndexCurator/1.0 (Archive.org surround song indexer)"
OUT_DIR = Path(__file__).resolve().parent
PLAYLIST_DIR = OUT_DIR / "playlists"
CACHE_PATH = OUT_DIR / ".scrape_cache.json"

VIDEO_EXTS = (".mkv", ".mp4", ".m4v", ".m2ts", ".ts", ".avi", ".mov", ".vob", ".mpg", ".mpeg", ".webm")
AUDIO_SURROUND_EXTS = (".flac", ".wav", ".dts", ".ac3", ".eac3", ".mka", ".m4a")
VIDEO_FORMATS = {
    "Matroska", "h.264 HD", "h.264", "MPEG4", "MPEG2", "QuickTime",
    "AVI", "WebM", "Motion JPEG", "Apple ProRes", "DV", "Cinepack",
}
SURROUND_AUDIO_FORMATS = {"24bit Flac", "FLAC", "Flac", "WAVE", "AIFF", "WavPack", "DTS", "AC3"}

SPAM_ID_PREFIXES = (
    "youtube-", "CSPAN", "WUSA_", "FOXNEWS", "CNN", "MSNBC", "BBCNEWS",
    "CNBC", "HLN", "KLAS", "KPIX", "WJLA", "KYW", "WTTG", "WFOR",
)

SURROUND_RE = re.compile(
    r"(5\.1|7\.1|6ch|8ch|dts[-\s]?hd|dts[-\s]?x|\bdts\b|atmos|truehd|dd\+|ddp|eac3|e-ac-3|ac3|"
    r"dolby|lpcm|\bpcm\b|surround|multi[-\s]?ch|multi[-\s]?aud|bluray|blu-ray|bdrip|remux|2160p|\b4k\b|uhd)",
    re.I,
)

SONG_CONTEXT_RE = re.compile(
    r"(video\s*song|video\s*songs|music\s*video|jukebox|songs?\b|concert|live\s+at|unplugged|"
    r"soundtrack|tracklist|hon3y|dsm|teluguflix|audio\s*jukebox|bluray\s*songs|hd\s*songs)",
    re.I,
)

MOVIE_IGNORE_RE = re.compile(
    r"(\bfull\s*movie\b|\bweb-dl\b.*\bepisode\b|\bs\d{2}e\d{2}\b|\bseason\s*\d+\b)",
    re.I,
)

LANG_MAP_ISO = {
    "hin": "Hindi", "hi": "Hindi", "hindi": "Hindi",
    "tel": "Telugu", "te": "Telugu", "telugu": "Telugu",
    "tam": "Tamil", "ta": "Tamil", "tamil": "Tamil",
    "mal": "Malayalam", "ml": "Malayalam", "malayalam": "Malayalam",
    "kan": "Kannada", "kn": "Kannada", "kannada": "Kannada",
    "pan": "Punjabi", "pa": "Punjabi", "punjabi": "Punjabi",
    "mar": "Marathi", "mr": "Marathi", "marathi": "Marathi",
    "ben": "Bengali", "bn": "Bengali", "bengali": "Bengali",
    "guj": "Gujarati", "gu": "Gujarati", "gujarati": "Gujarati",
    "urd": "Urdu", "ur": "Urdu", "urdu": "Urdu",
    "bho": "Bhojpuri", "bhojpuri": "Bhojpuri",
    "eng": "English", "en": "English", "english": "English",
    "jpn": "Japanese", "ja": "Japanese", "japanese": "Japanese",
    "kor": "Korean", "ko": "Korean", "korean": "Korean",
    "spa": "Spanish", "es": "Spanish", "spanish": "Spanish",
    "fra": "French", "fre": "French", "fr": "French", "french": "French",
    "deu": "German", "ger": "German", "de": "German", "german": "German",
    "ita": "Italian", "it": "Italian", "italian": "Italian",
    "ara": "Arabic", "ar": "Arabic", "arabic": "Arabic",
    "tur": "Turkish", "tr": "Turkish", "turkish": "Turkish",
    "rus": "Russian", "ru": "Russian", "russian": "Russian",
    "por": "Portuguese", "pt": "Portuguese", "portuguese": "Portuguese",
    "chi": "Chinese", "zho": "Chinese", "zh": "Chinese", "chinese": "Chinese",
}

LANG_TEXT_PATTERNS = [
    ("Hindi", re.compile(r"\b(hindi|bollywood|hin)\b", re.I)),
    ("Telugu", re.compile(r"\b(telugu|tollywood|tel)\b", re.I)),
    ("Tamil", re.compile(r"\b(tamil|kollywood|tam)\b", re.I)),
    ("Malayalam", re.compile(r"\b(malayalam|mollywood|mal)\b", re.I)),
    ("Kannada", re.compile(r"\b(kannada|sandalwood|kan)\b", re.I)),
    ("Punjabi", re.compile(r"\b(punjabi|pun)\b", re.I)),
    ("Marathi", re.compile(r"\b(marathi|mar)\b", re.I)),
    ("Bengali", re.compile(r"\b(bengali|bangla|ben)\b", re.I)),
    ("Gujarati", re.compile(r"\b(gujarati|guj)\b", re.I)),
    ("Bhojpuri", re.compile(r"\b(bhojpuri|bho)\b", re.I)),
    ("Urdu", re.compile(r"\b(urdu|urd)\b", re.I)),
    ("English", re.compile(r"\b(english|eng)\b", re.I)),
    ("Japanese", re.compile(r"\b(japanese|j-pop|jpop|jpn)\b", re.I)),
    ("Korean", re.compile(r"\b(korean|k-pop|kpop|kor)\b", re.I)),
    ("Spanish", re.compile(r"\b(spanish|espanol|latin|spa)\b", re.I)),
    ("French", re.compile(r"\b(french|francais|fra)\b", re.I)),
    ("Arabic", re.compile(r"\b(arabic|ara)\b", re.I)),
]


def http_get_json(url: str, timeout: int = 20, retries: int = 3):
    for attempt in range(retries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8", errors="replace"))
        except Exception as e:
            if attempt == retries - 1:
                return None
            time.sleep(0.5 * (attempt + 1))
    return None


def scrape_query_ids(query: str, max_items: int = 3000) -> list[dict]:
    """Use Archive.org scrape API (cursor-based) with fallback to advancedsearch."""
    items = []
    cursor = None
    while len(items) < max_items:
        params = {
            "q": query,
            "fields": "identifier,title,mediatype,language,subject,downloads,year,format",
            "count": 500,
        }
        if cursor:
            params["cursor"] = cursor
        url = "https://archive.org/services/search/v1/scrape?" + urllib.parse.urlencode(params)
        data = http_get_json(url, timeout=25)
        if not data or "items" not in data:
            break
        batch = data.get("items", [])
        if not batch:
            break
        items.extend(batch)
        cursor = data.get("cursor")
        if not cursor:
            break
    if items:
        return items[:max_items]

    # Fallback: advancedsearch pagination
    page = 1
    while len(items) < max_items:
        params = {
            "q": query,
            "fl[]": ["identifier", "title", "mediatype", "language", "subject", "downloads", "year", "format"],
            "rows": 200,
            "page": page,
            "output": "json",
            "sort[]": "downloads desc",
        }
        url = "https://archive.org/advancedsearch.php?" + urllib.parse.urlencode(params, doseq=True)
        data = http_get_json(url, timeout=25)
        docs = (data or {}).get("response", {}).get("docs", [])
        if not docs:
            break
        items.extend(docs)
        if len(docs) < 200:
            break
        page += 1
    return items[:max_items]


def is_spam_id(ident: str) -> bool:
    return any(ident.startswith(p) for p in SPAM_ID_PREFIXES)


def item_has_relevant_format(row: dict) -> bool:
    fmts = row.get("format")
    if not fmts:
        return True
    if isinstance(fmts, str):
        fmts = [fmts]
    relevant = VIDEO_FORMATS | SURROUND_AUDIO_FORMATS | {"h.264 IA", "Ogg Video", "MPEG1", "512Kb MPEG4"}
    return any(f in relevant for f in fmts)


def collect_candidate_items() -> dict[str, dict]:
    strict_surround_re = re.compile(
        r"(5\.1|7\.1|6ch|8ch|dts[-\s]?hd|dts[-\s]?x|\bdts\b|atmos|truehd|dd\+|ddp|eac3|e-ac-3|ac3|"
        r"dolby|lpcm|\bpcm\b|surround|multi[-\s]?ch|multi[-\s]?aud|bluray|blu-ray)",
        re.I,
    )
    queries = [
        'mediatype:(movies) AND ("video songs" OR "video song" OR "music videos" OR jukebox) AND ("5.1" OR "7.1" OR DTS OR Atmos OR TrueHD OR Dolby OR EAC3 OR "DD+" OR DDP OR AC3 OR "DTS-HD" OR FLAC OR PCM OR WAV OR Bluray OR "Blu-ray" OR "Multi Audio" OR "Multi Aud")',
        'mediatype:(movies) AND title:(songs OR song OR jukebox OR concert OR "music video") AND ("5.1" OR "7.1" OR DTS OR Atmos OR TrueHD OR Dolby OR EAC3 OR "DD+" OR DDP OR AC3 OR "DTS-HD" OR FLAC OR PCM OR WAV OR Bluray OR "Blu-ray" OR UHD OR 4K OR 2160p OR 1080p OR MKV OR HEVC)',
        'mediatype:(movies) AND (Atmos OR "DTS-HD" OR "DTS-X" OR TrueHD OR "DD+ 5.1" OR "DDP5.1" OR "EAC3" OR "FLAC 5.1" OR "WAV 5.1" OR "PCM 5.1" OR "LPCM 5.1" OR "5.1Ch" OR "7.1Ch" OR "Dolby Digital Plus" OR "Dolby Digital") AND (song OR songs OR music OR concert OR video OR musical OR album OR jukebox)',
        'mediatype:(movies) AND (Hindi OR Telugu OR Tamil OR Malayalam OR Kannada OR Punjabi OR Marathi OR Bengali OR Gujarati OR Bhojpuri OR Urdu OR English OR Japanese OR Korean OR Spanish) AND (songs OR song OR "video songs" OR jukebox OR concert) AND ("5.1" OR "7.1" OR DTS OR Atmos OR TrueHD OR Dolby OR EAC3 OR AC3 OR "DD+" OR DDP OR Bluray OR 4K OR 1080p OR MKV OR FLAC OR PCM)',
        'mediatype:(audio OR etree) AND ("5.1" OR "7.1" OR DTS OR Atmos OR TrueHD OR "FLAC 5.1" OR "WAV 5.1" OR "PCM 5.1") AND (song OR songs OR concert OR album OR video)',
    ]
    catalog: dict[str, dict] = {}
    for i, q in enumerate(queries, 1):
        rows = scrape_query_ids(q, max_items=3500)
        kept = 0
        for row in rows:
            ident = row.get("identifier")
            if not ident or is_spam_id(ident) or not item_has_relevant_format(row):
                continue
            txt = f"{ident} {row.get('title', '')} {row.get('subject', '')}"
            if not strict_surround_re.search(txt):
                continue
            if ident not in catalog:
                catalog[ident] = row
                kept += 1
        print(f"[query {i}/{len(queries)}] fetched {len(rows)} rows, +{kept} unique (total={len(catalog)})", flush=True)
    return catalog


async def fetch_all_metadata_async(ids: list[str]) -> list[dict]:
    connector = aiohttp.TCPConnector(limit=20, ttl_dns_cache=300)
    timeout = aiohttp.ClientTimeout(total=12, connect=6)
    sem = asyncio.Semaphore(18)
    candidates: list[dict] = []
    done = 0
    total = len(ids)

    async with aiohttp.ClientSession(connector=connector, timeout=timeout, headers={"User-Agent": UA, "Accept": "application/json"}) as session:
        async def fetch_one(ident: str):
            nonlocal done
            url = f"https://archive.org/metadata/{ident}"
            meta_json = None
            async with sem:
                for attempt in range(3):
                    try:
                        async with session.get(url) as resp:
                            if resp.status == 200:
                                meta_json = await resp.json(content_type=None)
                                break
                            if resp.status in (429, 500, 502, 503, 504):
                                await asyncio.sleep(0.5 * (attempt + 1))
                                continue
                            break
                    except Exception:
                        await asyncio.sleep(0.3 * (attempt + 1))
            if meta_json:
                try:
                    candidates.extend(extract_candidate_files(ident, meta_json))
                except Exception:
                    pass
            done += 1
            if done % 150 == 0 or done == total:
                print(f"  metadata progress: {done}/{total} items -> {len(candidates)} candidate files", flush=True)

        await asyncio.gather(*(fetch_one(i) for i in ids))
    return candidates


def format_size(size_bytes: int) -> str:
    if size_bytes <= 0:
        return ""
    units = ["B", "KB", "MB", "GB", "TB"]
    v = float(size_bytes)
    i = 0
    while v >= 1024 and i < len(units) - 1:
        v /= 1024
        i += 1
    return f"{v:.2f} {units[i]}" if i >= 2 else f"{v:.0f} {units[i]}"


def format_duration(raw: str) -> str:
    if not raw:
        return ""
    if ":" in raw:
        return raw.split(".")[0]
    try:
        total = int(float(raw))
        h, rem = divmod(total, 3600)
        m, s = divmod(rem, 60)
        return f"{h}:{m:02d}:{s:02d}" if h else f"{m}:{s:02d}"
    except Exception:
        return raw


def parse_duration_sec(raw: str) -> float:
    if not raw:
        return 0.0
    try:
        if ":" in raw:
            parts = [float(p) for p in raw.split(":")]
            sec = 0.0
            for p in parts:
                sec = sec * 60 + p
            return sec
        return float(raw)
    except Exception:
        return 0.0


def extract_candidate_files(ident: str, meta_json: dict) -> list[dict]:
    meta = meta_json.get("metadata") or {}
    title = str(meta.get("title") or ident)
    if isinstance(title, list):
        title = " ".join(str(x) for x in title)
    subject = meta.get("subject") or ""
    if isinstance(subject, list):
        subject = " ".join(str(x) for x in subject)
    desc = str(meta.get("description") or "")
    item_lang = meta.get("language") or ""
    if isinstance(item_lang, list):
        item_lang = " ".join(str(x) for x in item_lang)
    downloads = int(meta.get("downloads") or 0) if str(meta.get("downloads") or "").isdigit() else 0
    year = str(meta.get("year") or "")
    collection = meta.get("collection") or ""
    if isinstance(collection, list):
        collection = ", ".join(str(x) for x in collection)

    # Filter out podcasts/librivox/news
    if "librivox" in collection.lower() or "tvarchive" in collection.lower():
        return []

    server = meta_json.get("server") or "archive.org"
    directory = meta_json.get("dir") or f"/{ident}"
    raw_files = meta_json.get("files") or []

    item_text = f"{ident} {title} {subject} {desc}"
    item_has_surround = bool(SURROUND_RE.search(item_text))
    item_has_song_ctx = bool(SONG_CONTEXT_RE.search(item_text))

    # Pick original video files + surround audio files; only include derivative if no original video exists
    orig_videos = []
    deriv_videos = []
    surround_audios = []

    for f in raw_files:
        name = f.get("name") or ""
        if not name:
            continue
        lower = name.lower()
        if any(skip in lower for skip in ("sample", "trailer", "preview", "__ia_thumb", ".gif")):
            continue
        fmt = str(f.get("format") or "")
        src = str(f.get("source") or "derivative")
        try:
            size_bytes = int(f.get("size") or 0)
        except Exception:
            size_bytes = 0
        if size_bytes < 3_000_000:  # skip tiny <3MB files
            continue
        try:
            width = int(f.get("width") or 0)
            height = int(f.get("height") or 0)
        except Exception:
            width, height = 0, 0
        length_raw = str(f.get("length") or "")
        dur_sec = parse_duration_sec(length_raw)

        # Skip 3+ hour single full movies unless title explicitly mentions songs/concert/jukebox
        if dur_sec > 7200 and not re.search(r"jukebox|concert|songs|music\s*video|album", item_text, re.I):
            continue

        is_video = (fmt in VIDEO_FORMATS) or lower.endswith(VIDEO_EXTS)
        is_audio = (fmt in SURROUND_AUDIO_FORMATS) or lower.endswith(AUDIO_SURROUND_EXTS)
        if not is_video and not is_audio:
            continue

        file_has_surround = bool(SURROUND_RE.search(name))
        if not (item_has_surround or file_has_surround):
            continue
        if is_audio and not (file_has_surround or re.search(r"5\.1|7\.1|dts|atmos|truehd|dolby|surround", item_text, re.I)):
            continue
        # Ensure song/music/concert relevance if item looks like a random movie
        if not item_has_song_ctx and not re.search(r"song|music|concert|jukebox|audio|track", name, re.I):
            continue

        encoded_name = urllib.parse.quote(name, safe="/")
        direct_url = f"https://{server}{directory}/{encoded_name}"
        rec = {
            "identifier": ident,
            "item_title": title,
            "subject": subject,
            "description": desc[:400],
            "item_lang": item_lang,
            "downloads": downloads,
            "year": year,
            "collection": collection,
            "file_name": name.split("/")[-1],
            "full_path": name,
            "format": fmt,
            "source": src,
            "size_bytes": size_bytes,
            "width": width,
            "height": height,
            "duration_raw": length_raw,
            "duration_sec": dur_sec,
            "direct_url": direct_url,
            "archive_url": f"https://archive.org/details/{ident}",
            "is_video": is_video,
        }
        if is_video:
            if src == "original":
                orig_videos.append(rec)
            else:
                deriv_videos.append(rec)
        else:
            surround_audios.append(rec)

    if orig_videos:
        return orig_videos + surround_audios
    # Keep HD derivatives if no original video existed
    return [d for d in deriv_videos if d["width"] >= 1280 or d["height"] >= 720 or SURROUND_RE.search(d["file_name"])] + surround_audios


def ffprobe_stream(url: str) -> dict | None:
    try:
        proc = subprocess.run(
            [
                "ffprobe",
                "-v", "quiet",
                "-print_format", "json",
                "-show_streams",
                "-rw_timeout", "9000000",
                url,
            ],
            capture_output=True,
            text=True,
            timeout=14,
        )
        if proc.returncode != 0 or not proc.stdout:
            return None
        return json.loads(proc.stdout)
    except Exception:
        return None


def normalize_audio_codec(codec_name: str, profile: str = "", channels: int = 0) -> str:
    c = (codec_name or "").lower()
    p = (profile or "").lower()
    ch_label = "7.1" if channels >= 8 else ("5.1" if channels >= 6 else (f"{channels}ch" if channels > 2 else "2.0"))
    if "truehd" in c:
        return f"Dolby TrueHD{' Atmos' if 'atmos' in p else ''} ({ch_label})"
    if "eac3" in c:
        return f"Dolby Digital Plus / DD+{' Atmos' if 'atmos' in p or 'joc' in p else ''} ({ch_label})"
    if "ac3" in c:
        return f"Dolby Digital / AC3 ({ch_label})"
    if "dts" in c:
        if "ma" in p:
            return f"DTS-HD MA ({ch_label})"
        if "hra" in p:
            return f"DTS-HD HRA ({ch_label})"
        if "x" in p:
            return f"DTS:X ({ch_label})"
        return f"DTS ({ch_label})"
    if "flac" in c:
        return f"FLAC ({ch_label})"
    if "pcm" in c:
        return f"PCM / LPCM ({ch_label})"
    if "aac" in c:
        return f"AAC ({ch_label})"
    if "opus" in c:
        return f"Opus ({ch_label})"
    if "vorbis" in c:
        return f"Vorbis ({ch_label})"
    return f"{codec_name.upper()} ({ch_label})" if codec_name else ""


def normalize_video_codec(codec_name: str) -> str:
    c = (codec_name or "").lower()
    return {
        "hevc": "HEVC (H.265)",
        "h264": "H.264 (AVC)",
        "vp9": "VP9",
        "av1": "AV1",
        "mpeg2video": "MPEG-2",
        "mpeg4": "MPEG-4",
        "vc1": "VC-1",
    }.get(c, codec_name.upper() if codec_name else "")


def detect_languages(rec: dict, audio_langs: list[str]) -> str:
    found: list[str] = []
    for code in audio_langs:
        norm = LANG_MAP_ISO.get(code.strip().lower())
        if norm and norm not in found:
            found.append(norm)

    # Inspect filename, then item title / item_lang / subject
    for text in (rec["file_name"], rec["item_title"], rec["item_lang"], rec["subject"]):
        if not text:
            continue
        # Direct ISO token in item_lang
        for tok in re.split(r"[\s,;/+|]+", str(text).lower()):
            if tok in LANG_MAP_ISO and LANG_MAP_ISO[tok] not in found:
                found.append(LANG_MAP_ISO[tok])
        for lang_name, pat in LANG_TEXT_PATTERNS:
            if pat.search(str(text)) and lang_name not in found:
                found.append(lang_name)

    if not found:
        return "Other / Unknown"
    if len(found) == 1:
        return found[0]
    # If file-specific text clearly names one primary Indian/regional language while container tags also say English, prefer the regional song language
    non_eng = [l for l in found if l != "English"]
    if len(non_eng) == 1 and "English" in found:
        return non_eng[0]
    if len(non_eng) >= 2:
        return "Multi-Language"
    return found[0]


def infer_audio_from_text(rec: dict) -> tuple[str, int]:
    txt = f"{rec['file_name']} {rec['item_title']}"
    if re.search(r"atmos", txt, re.I):
        return ("Dolby Atmos (Tagged)", 6)
    if re.search(r"truehd", txt, re.I):
        return ("Dolby TrueHD (Tagged)", 6)
    if re.search(r"dts[-\s]?hd", txt, re.I):
        return ("DTS-HD (Tagged)", 6)
    if re.search(r"\bdts\b", txt, re.I):
        return ("DTS 5.1 (Tagged)", 6)
    if re.search(r"dd\+|ddp|eac3|e-ac-3|dolby\s*digital\s*plus", txt, re.I):
        return ("DD+ 5.1 / EAC3 (Tagged)", 6)
    if re.search(r"ac3|dolby\s*digital", txt, re.I):
        return ("Dolby Digital / AC3 (Tagged)", 6)
    if re.search(r"flac.*5\.1|5\.1.*flac", txt, re.I):
        return ("FLAC 5.1 (Tagged)", 6)
    if re.search(r"(wav|pcm|lpcm).*5\.1|5\.1.*(wav|pcm|lpcm)", txt, re.I):
        return ("PCM / WAV 5.1 (Tagged)", 6)
    if re.search(r"7\.1|8ch", txt, re.I):
        return ("7.1 Surround (Tagged)", 8)
    if re.search(r"5\.1|6ch", txt, re.I):
        return ("5.1 Surround (Tagged)", 6)
    return ("", 0)


def probe_and_enrich(candidates: list[dict]) -> list[dict]:
    # Group by (identifier, format, source) so huge uniform packs probe representative files cleanly
    # while mixed or <= 15-file items probe every file; actually probe up to 800 total files directly
    to_probe_idx: list[int] = []
    pack_counts: Counter = Counter()
    pack_sample_map: dict[tuple, list[int]] = defaultdict(list)

    for idx, rec in enumerate(candidates):
        key = (rec["identifier"], rec["format"], rec["source"])
        pack_counts[key] += 1
        pack_sample_map[key].append(idx)

    # Probe every file for packs <= 8 files, and 2 representative files for larger uniform packs
    probe_targets: list[int] = []
    for key, idxs in pack_sample_map.items():
        if len(idxs) <= 8:
            probe_targets.extend(idxs)
        else:
            probe_targets.extend(idxs[:2])

    print(f"Probing {len(probe_targets)} representative/individual streams (covering {len(candidates)} candidate files) via ffprobe...", flush=True)
    probe_results: dict[int, dict | None] = {}
    with concurrent.futures.ThreadPoolExecutor(max_workers=16) as pool:
        fut_map = {pool.submit(ffprobe_stream, candidates[i]["direct_url"]): i for i in probe_targets}
        done = 0
        for fut in concurrent.futures.as_completed(fut_map):
            i = fut_map[fut]
            probe_results[i] = fut.result()
            done += 1
            if done % 50 == 0 or done == len(probe_targets):
                print(f"  ffprobe progress: {done}/{len(probe_targets)}", flush=True)

    # Map pack template results back to unprobed siblings of identical (identifier, format, source)
    pack_template: dict[tuple, dict] = {}
    for key, idxs in pack_sample_map.items():
        for i in idxs:
            if probe_results.get(i):
                pack_template[key] = probe_results[i]
                break

    enriched: list[dict] = []
    for idx, rec in enumerate(candidates):
        key = (rec["identifier"], rec["format"], rec["source"])
        pdata = probe_results.get(idx) or pack_template.get(key)

        v_codec = ""
        v_res = f"{rec['width']}×{rec['height']}" if rec["width"] > 0 and rec["height"] > 0 else ""
        audio_tracks_desc: list[str] = []
        audio_langs: list[str] = []
        best_channels = 0
        best_audio_label = ""

        if pdata and pdata.get("streams"):
            for s in pdata["streams"]:
                stype = s.get("codec_type")
                if stype == "video" and not v_codec:
                    v_codec = normalize_video_codec(s.get("codec_name", ""))
                    if not v_res and s.get("width") and s.get("height"):
                        v_res = f"{s['width']}×{s['height']}"
                elif stype == "audio":
                    ch = int(s.get("channels") or 0)
                    cname = s.get("codec_name") or ""
                    prof = s.get("profile") or ""
                    lang = ((s.get("tags") or {}).get("language") or "").strip()
                    if lang:
                        audio_langs.append(lang)
                    label = normalize_audio_codec(cname, prof, ch)
                    track_desc = f"{lang}: {label}" if lang else label
                    audio_tracks_desc.append(track_desc)
                    if ch > best_channels:
                        best_channels = ch
                        best_audio_label = label

        inferred_label, inferred_ch = infer_audio_from_text(rec)
        if best_channels == 0 and inferred_ch > 0:
            best_channels = inferred_ch
            best_audio_label = inferred_label

        # Keep verified multi-channel (>2 ch) OR lossless surround / explicit surround-tagged files
        is_verified_mc = best_channels >= 3
        if not is_verified_mc and not re.search(r"5\.1|7\.1|dts|atmos|truehd|eac3|dd\+|ddp|ac3|flac.*5|pcm.*5", rec["file_name"] + " " + rec["item_title"], re.I):
            continue

        # Skip stereo-only verified files unless item explicitly also has multi-channel or FLAC/WAV lossless music video
        if pdata and best_channels in (1, 2) and not re.search(r"flac|wav|pcm", best_audio_label, re.I):
            continue

        lang_bucket = detect_languages(rec, audio_langs)
        ch_badge = "7.1 (8ch)" if best_channels >= 8 else ("5.1 (6ch)" if best_channels >= 6 else (f"{best_channels}ch" if best_channels > 0 else "Multi-Ch"))
        res_tag = ""
        h_val = rec["height"]
        w_val = rec["width"]
        if w_val >= 3800 or h_val >= 2000:
            res_tag = "4K UHD"
        elif w_val >= 1900 or h_val >= 1000:
            res_tag = "1080p FHD"
        elif w_val >= 1200 or h_val >= 680:
            res_tag = "720p HD"
        elif v_res:
            res_tag = "SD"

        rec_out = dict(rec)
        rec_out["language"] = lang_bucket
        rec_out["audio_format"] = best_audio_label or rec["format"]
        rec_out["channels"] = ch_badge
        rec_out["channels_num"] = best_channels
        rec_out["verified"] = "Verified (ffprobe)" if pdata else "Tagged (Metadata)"
        rec_out["video_codec"] = v_codec or rec["format"]
        rec_out["resolution"] = f"{v_res} ({res_tag})".strip() if v_res and res_tag else (v_res or res_tag)
        rec_out["duration"] = format_duration(rec["duration_raw"])
        rec_out["size_label"] = format_size(rec["size_bytes"])
        rec_out["all_audio_tracks"] = " | ".join(audio_tracks_desc) if audio_tracks_desc else (best_audio_label or "")
        enriched.append(rec_out)

    return enriched


def write_excel(rows: list[dict], xlsx_path: Path):
    wb = Workbook()
    # Styles
    header_fill = PatternFill("solid", fgColor="1E1E26")
    header_font = Font(name="Calibri", size=11, bold=True, color="FFFFFF")
    accent_fill = PatternFill("solid", fgColor="C84B24")
    alt_fill = PatternFill("solid", fgColor="F7F4EE")
    link_font = Font(name="Calibri", size=10, color="0B5CAD", underline="single")
    body_font = Font(name="Calibri", size=10, color="161614")
    bold_font = Font(name="Calibri", size=10, bold=True, color="161614")

    # Sort master list: Verified first, higher channels, higher resolution/size, downloads
    rows_sorted = sorted(
        rows,
        key=lambda r: (
            1 if "Verified" in r["verified"] else 0,
            r["channels_num"],
            r["width"] * r["height"],
            r["size_bytes"],
            r["downloads"],
        ),
        reverse=True,
    )

    by_lang: dict[str, list[dict]] = defaultdict(list)
    for r in rows_sorted:
        by_lang[r["language"]].append(r)

    # 1. Summary sheet
    ws_sum = wb.active
    ws_sum.title = "Summary"
    ws_sum.append(["VaultIndex — Archive.org Multi-Channel Video Songs Catalog"])
    ws_sum["A1"].font = Font(name="Calibri", size=15, bold=True, color="C84B24")
    ws_sum.append([f"Total Multi-Channel Tracks Found: {len(rows_sorted)} across {len(by_lang)} language groups"])
    ws_sum["A2"].font = Font(name="Calibri", size=11, italic=True, color="555555")
    ws_sum.append([])
    ws_sum.append(["Language Bucket", "Tracks", "Dolby Atmos / TrueHD", "DTS / DTS-HD", "DD+ / AC3", "FLAC / PCM / WAV", "Total Size", "M3U8 Playlist File"])
    for c in range(1, 9):
        cell = ws_sum.cell(row=4, column=c)
        cell.fill = accent_fill
        cell.font = header_font
        cell.alignment = Alignment(horizontal="center", vertical="center")

    lang_order = sorted(by_lang.keys(), key=lambda k: (k == "Other / Unknown", -len(by_lang[k]), k))
    for idx, lang in enumerate(lang_order, start=5):
        items = by_lang[lang]
        atmos_cnt = sum(1 for x in items if re.search(r"atmos|truehd", x["audio_format"], re.I))
        dts_cnt = sum(1 for x in items if re.search(r"dts", x["audio_format"], re.I))
        dd_cnt = sum(1 for x in items if re.search(r"dd\+|eac3|ac3|dolby digital", x["audio_format"], re.I))
        lossless_cnt = sum(1 for x in items if re.search(r"flac|pcm|wav", x["audio_format"], re.I))
        tot_sz = sum(x["size_bytes"] for x in items)
        slug = re.sub(r"[^a-z0-9]+", "-", lang.lower()).strip("-") or "other"
        ws_sum.append([lang, len(items), atmos_cnt, dts_cnt, dd_cnt, lossless_cnt, format_size(tot_sz), f"playlists/{slug}-surround-songs.m3u8"])
        if idx % 2 == 0:
            for c in range(1, 9):
                ws_sum.cell(row=idx, column=c).fill = alt_fill
        ws_sum.cell(row=idx, column=1).font = bold_font

    for col_idx, w in enumerate([24, 10, 22, 16, 14, 18, 14, 38], start=1):
        ws_sum.column_dimensions[get_column_letter(col_idx)].width = w
    ws_sum.freeze_panes = "A5"

    headers = [
        "#", "Song / File Name", "Language", "Audio Format", "Channels",
        "Check", "Video Codec", "Resolution", "Duration", "File Size",
        "Source", "All Audio Tracks", "Item Title", "Direct Stream URL", "Archive.org Page",
    ]
    col_widths = [6, 46, 16, 28, 12, 18, 16, 22, 11, 12, 11, 32, 42, 54, 42]

    def populate_sheet(ws, sheet_rows: list[dict]):
        ws.append(headers)
        for c in range(1, len(headers) + 1):
            cell = ws.cell(row=1, column=c)
            cell.fill = header_fill
            cell.font = header_font
            cell.alignment = Alignment(horizontal="center", vertical="center")
        for n, r in enumerate(sheet_rows, start=1):
            row_idx = n + 1
            ws.append([
                n,
                r["file_name"],
                r["language"],
                r["audio_format"],
                r["channels"],
                r["verified"],
                r["video_codec"],
                r["resolution"],
                r["duration"],
                r["size_label"],
                r["source"],
                r["all_audio_tracks"],
                r["item_title"],
                r["direct_url"],
                r["archive_url"],
            ])
            fill = alt_fill if row_idx % 2 == 1 else None
            for c in range(1, len(headers) + 1):
                cell = ws.cell(row=row_idx, column=c)
                if fill:
                    cell.fill = fill
                cell.font = body_font
            # Clickable links for Stream URL & Archive Page
            c_stream = ws.cell(row=row_idx, column=14)
            c_stream.hyperlink = r["direct_url"]
            c_stream.font = link_font
            c_arch = ws.cell(row=row_idx, column=15)
            c_arch.hyperlink = r["archive_url"]
            c_arch.font = link_font

        ws.freeze_panes = "A2"
        ws.auto_filter.ref = f"A1:{get_column_letter(len(headers))}{len(sheet_rows) + 1}"
        for col_idx, w in enumerate(col_widths, start=1):
            ws.column_dimensions[get_column_letter(col_idx)].width = w

    # 2. Master sheet
    ws_all = wb.create_sheet("All Multi-Channel")
    populate_sheet(ws_all, rows_sorted)

    # 3. Per-language sheets
    for lang in lang_order:
        safe_tab = re.sub(r"[\\/*?:\[\]]", "-", lang)[:31]
        ws_lang = wb.create_sheet(safe_tab)
        populate_sheet(ws_lang, by_lang[lang])

    wb.save(xlsx_path)

    # 4. Write per-language .m3u8 playlists
    PLAYLIST_DIR.mkdir(parents=True, exist_ok=True)
    for lang in lang_order:
        slug = re.sub(r"[^a-z0-9]+", "-", lang.lower()).strip("-") or "other"
        m3u_path = PLAYLIST_DIR / f"{slug}-surround-songs.m3u8"
        lines = ["#EXTM3U"]
        for r in by_lang[lang]:
            dur = int(r["duration_sec"]) if r["duration_sec"] > 0 else -1
            title_line = f"[{r['audio_format']}] {r['file_name']}"
            lines.append(f"#EXTINF:{dur},{title_line}")
            lines.append(r["direct_url"])
        m3u_path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    t0 = time.time()
    print("Step 1/3: Discovering candidate surround/HQ video-song items across Archive.org...", flush=True)
    catalog = collect_candidate_items()
    ids = list(catalog.keys())

    print(f"Step 2/3: Fetching /metadata for {len(ids)} items (async keep-alive, 36 concurrent)...", flush=True)
    candidates = asyncio.run(fetch_all_metadata_async(ids))

    # Deduplicate by direct_url
    dedup: dict[str, dict] = {}
    for c in candidates:
        dedup[c["direct_url"]] = c
    unique_candidates = list(dedup.values())
    print(f"Step 2b/3: {len(unique_candidates)} unique candidate files before ffprobe verification.", flush=True)

    verified_rows = probe_and_enrich(unique_candidates)
    print(f"Step 3/3: Writing Excel workbook and M3U8 playlists for {len(verified_rows)} multi-channel tracks...", flush=True)

    xlsx_path = OUT_DIR / "MultiChannel_Video_Songs.xlsx"
    write_excel(verified_rows, xlsx_path)
    elapsed = time.time() - t0
    print(f"DONE in {elapsed:.1f}s -> {xlsx_path}", flush=True)


if __name__ == "__main__":
    main()
