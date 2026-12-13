use crate::models::{ArchiveFile, ArchiveItem, BucketTrack, ScoreBreakdown, SearchParseResponse};
use serde_json::Value;
use std::collections::HashSet;

fn is_hq_video(fmt: &str) -> bool {
    matches!(
        fmt,
        "Matroska"
            | "h.264 HD"
            | "h.264"
            | "MPEG4"
            | "MPEG2"
            | "MPEG-TS"
            | "QuickTime"
            | "AVI"
            | "WebM"
            | "Motion JPEG"
            | "Apple ProRes"
            | "DV"
            | "Cinepack"
            | "DVD Video"
            | "DVD"
            | "Blu-ray"
            | "ISO Image"
    )
}

fn is_lossless_audio(fmt: &str) -> bool {
    matches!(
        fmt,
        "24bit Flac"
            | "FLAC"
            | "Flac"
            | "WAVE"
            | "Shorten"
            | "SHN"
            | "Apple Lossless"
            | "AIFF"
            | "APE"
            | "WavPack"
    )
}

fn is_std_audio(fmt: &str) -> bool {
    matches!(
        fmt,
        "VBR MP3" | "MP3" | "128Kbps MP3" | "64Kbps MP3" | "Ogg Vorbis" | "AAC" | "M4A" | "Opus"
    )
}

fn is_subtitle_fmt(fmt: &str) -> bool {
    matches!(
        fmt,
        "SubRip" | "WebVTT" | "Closed Caption Text" | "SubViewer" | "SubStation Alpha"
    )
}

fn is_metadata_fmt(fmt: &str) -> bool {
    matches!(
        fmt,
        "Metadata"
            | "Archive BitTorrent"
            | "Item Tile"
            | "Thumbnail"
            | "Animated GIF"
            | "Columbia Peaks"
            | "Essentia High GGauss"
            | "Essentia Low GGauss"
            | "Essentia High GZ"
            | "Essentia Low GZ"
            | "Flac FingerPrint"
            | "Checksums"
            | "Spectrogram"
            | "JPEG Thumb"
            | "Single Page Processed JPEG"
            | "Cloth Cover Detection Log"
            | "OCR Page Index"
            | "Page Numbers JSON"
            | "Scandata"
            | "Single Page Processed JP2 ZIP"
            | "Djvu XML"
            | "Video Index"
            | "ASR"
            | "JSON"
            | "Unknown"
    )
}

fn is_trusted_collection(c: &str) -> bool {
    matches!(
        c,
        "feature_films"
            | "opensource_movies"
            | "prelinger"
            | "film_noir"
            | "animationandcartoons"
            | "classic_tv"
            | "moviesandfilms"
            | "silent_films"
            | "etree"
            | "audio_music"
            | "librivoxaudio"
            | "opensource_audio"
            | "netlabels"
            | "78rpm"
            | "radioprograms"
            | "nasa"
            | "smithsonian"
            | "gutenberg"
            | "americana"
    )
}

fn val_str(v: Option<&Value>) -> String {
    match v {
        Some(Value::String(s)) => s.clone(),
        Some(Value::Number(n)) => n.to_string(),
        Some(Value::Bool(b)) => b.to_string(),
        Some(Value::Array(arr)) => arr
            .iter()
            .filter_map(|x| x.as_str().map(|s| s.to_string()))
            .collect::<Vec<_>>()
            .join(", "),
        _ => String::new(),
    }
}

fn val_str_list(v: Option<&Value>) -> Vec<String> {
    match v {
        Some(Value::Array(arr)) => arr
            .iter()
            .filter_map(|x| x.as_str())
            .filter(|s| !s.is_empty())
            .map(|s| s.to_string())
            .collect(),
        Some(Value::String(s)) if !s.is_empty() => vec![s.clone()],
        _ => Vec::new(),
    }
}

fn val_i64(v: Option<&Value>) -> i64 {
    match v {
        Some(Value::Number(n)) => n.as_i64().unwrap_or(0),
        Some(Value::String(s)) => s.trim().parse::<i64>().unwrap_or(0),
        _ => 0,
    }
}

fn val_f64(v: Option<&Value>) -> f64 {
    match v {
        Some(Value::Number(n)) => n.as_f64().unwrap_or(0.0),
        Some(Value::String(s)) => s.trim().parse::<f64>().unwrap_or(0.0),
        _ => 0.0,
    }
}

fn strip_html(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    let mut in_tag = false;
    let mut prev_ws = true;
    for ch in raw.chars() {
        if ch == '<' {
            in_tag = true;
            if !prev_ws {
                out.push(' ');
                prev_ws = true;
            }
            continue;
        }
        if ch == '>' {
            in_tag = false;
            continue;
        }
        if in_tag {
            continue;
        }
        if ch.is_whitespace() {
            if !prev_ws {
                out.push(' ');
                prev_ws = true;
            }
        } else {
            out.push(ch);
            prev_ws = false;
        }
    }
    out.trim().to_string()
}

fn is_year_token(t: &str) -> bool {
    if t.len() != 4 {
        return false;
    }
    let b = t.as_bytes();
    b.iter().all(|c| c.is_ascii_digit()) && (t.starts_with("18") || t.starts_with("19") || t.starts_with("20"))
}

fn tokenize_query(q: &str) -> Vec<String> {
    let mut cleaned = String::with_capacity(q.len());
    for ch in q.chars() {
        if matches!(ch, '"' | '\'' | '(' | ')') {
            cleaned.push(' ');
        } else {
            cleaned.push(ch);
        }
    }
    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for raw in cleaned.split(|c: char| !c.is_ascii_alphanumeric()) {
        if raw.len() < 2 {
            continue;
        }
        if matches!(raw.to_ascii_uppercase().as_str(), "AND" | "OR" | "NOT") {
            continue;
        }
        let low = raw.to_ascii_lowercase();
        if seen.insert(low.clone()) {
            out.push(low);
        }
    }
    out
}

fn normalize_alnum_spaces(low: &str) -> String {
    let mut out = String::with_capacity(low.len());
    let mut prev_ws = true;
    for ch in low.chars() {
        if ch.is_ascii_alphanumeric() {
            out.push(ch);
            prev_ws = false;
        } else if !prev_ws {
            out.push(' ');
            prev_ws = true;
        }
    }
    out.trim().to_string()
}

fn score_item(mut doc: ArchiveItem, query: &str) -> ArchiveItem {
    let tokens = tokenize_query(query);
    let non_year: Vec<String> = tokens.iter().filter(|t| !is_year_token(t)).cloned().collect();
    let year_tokens: Vec<String> = tokens.iter().filter(|t| is_year_token(t)).cloned().collect();

    let title_low = doc.title.to_lowercase();
    let id_low = doc.identifier.to_lowercase();
    let creator_low = doc.creator.to_lowercase();
    let desc_low = doc.description.to_lowercase();

    let mut match_pts = 0.0f64;
    let check_tokens = if non_year.is_empty() { &tokens } else { &non_year };
    let clean_query = non_year.join(" ");
    let clean_title = normalize_alnum_spaces(&title_low);

    if check_tokens.is_empty() {
        match_pts = 36.0;
    } else {
        let title_hits = check_tokens.iter().filter(|t| title_low.contains(t.as_str())).count();
        let id_hits = check_tokens.iter().filter(|t| id_low.contains(t.as_str())).count();
        let creator_hits = check_tokens.iter().filter(|t| creator_low.contains(t.as_str())).count();
        let desc_hits = check_tokens.iter().filter(|t| desc_low.contains(t.as_str())).count();
        let n = check_tokens.len() as f64;
        let ratio = title_hits as f64 / n;

        match_pts += if !clean_query.is_empty() && clean_title == clean_query {
            40.0
        } else if !clean_query.is_empty() && clean_title.starts_with(&clean_query) {
            35.0
        } else if !clean_query.is_empty() && clean_title.contains(&clean_query) {
            32.0
        } else if (ratio - 1.0).abs() < f64::EPSILON {
            27.0
        } else {
            ratio * 20.0
        };
        if (ratio - 1.0).abs() < f64::EPSILON && clean_title.len() <= (clean_query.len() + 18).max(36) {
            match_pts += 3.0;
        }
        match_pts += ((id_hits as f64 / n) * 5.0).min(5.0);
        match_pts += ((creator_hits as f64 / n) * 6.0).min(6.0);
        if title_hits == 0 {
            match_pts += ((desc_hits as f64 / n) * 8.0).min(8.0);
        }
        if !year_tokens.is_empty() && year_tokens.iter().any(|y| y == &doc.year.to_string()) {
            match_pts += 5.0;
        }
    }
    match_pts = match_pts.min(45.0);

    let mut quality_pts = 0.0f64;
    let has_hq_video = doc.formats.iter().any(|f| is_hq_video(f));
    let has_lossless = doc.formats.iter().any(|f| is_lossless_audio(f));
    let has_std_audio = doc.formats.iter().any(|f| is_std_audio(f));
    let has_subs = doc.formats.iter().any(|f| is_subtitle_fmt(f));

    quality_pts += if has_hq_video || has_lossless {
        12.0
    } else if has_std_audio || !doc.content_formats.is_empty() {
        7.0
    } else {
        0.0
    };
    if doc
        .formats
        .iter()
        .any(|f| matches!(f.as_str(), "Matroska" | "24bit Flac" | "Flac" | "FLAC" | "h.264 HD"))
    {
        quality_pts += 4.0;
    }
    if has_subs {
        quality_pts += 3.0;
    }
    quality_pts += (doc.content_formats.len() as f64 * 1.1).min(6.0);
    if (1..40_000).contains(&doc.item_size) && matches!(doc.mediatype.as_str(), "movies" | "audio") {
        quality_pts = (quality_pts - 6.0).max(0.0);
    }
    quality_pts = quality_pts.min(25.0);

    let mut pop_pts = 0.0f64;
    if doc.downloads > 0 {
        pop_pts += (((doc.downloads + 1) as f64).log10() * 3.35).min(20.0);
    }
    if doc.avg_rating > 0.0 && doc.num_reviews > 0 {
        pop_pts += (doc.avg_rating / 5.0) * ((doc.num_reviews as f64 / 5.0).min(1.0)) * 6.0;
    }
    if doc
        .collections
        .iter()
        .any(|c| is_trusted_collection(&c.to_ascii_lowercase()))
    {
        pop_pts += 4.0;
    }
    pop_pts = pop_pts.min(30.0);

    let round1 = |v: f64| -> f64 { (v * 10.0).round() / 10.0 };
    doc.score = ScoreBreakdown {
        total: round1(match_pts + quality_pts + pop_pts),
        match_score: round1(match_pts),
        quality: round1(quality_pts),
        popularity: round1(pop_pts),
    };
    doc
}

pub fn parse_and_score_search_json(raw_json: &str, query: &str) -> String {
    let root: Value = match serde_json::from_str(raw_json) {
        Ok(v) => v,
        Err(_) => {
            return serde_json::to_string(&SearchParseResponse {
                num_found: 0,
                items: vec![],
            })
            .unwrap();
        }
    };
    let resp = match root.get("response").and_then(|r| r.as_object()) {
        Some(obj) => obj,
        None => {
            return serde_json::to_string(&SearchParseResponse {
                num_found: 0,
                items: vec![],
            })
            .unwrap();
        }
    };
    let num_found = val_i64(resp.get("numFound"));
    let docs = resp
        .get("docs")
        .and_then(|d| d.as_array())
        .cloned()
        .unwrap_or_default();

    let mut items = Vec::with_capacity(docs.len());
    for el in docs {
        let obj = match el.as_object() {
            Some(o) => o,
            None => continue,
        };
        let id = val_str(obj.get("identifier"));
        if id.trim().is_empty() {
            continue;
        }
        let formats = val_str_list(obj.get("format"));
        let content_formats = formats
            .iter()
            .filter(|f| !is_metadata_fmt(f))
            .cloned()
            .collect();
        let title_raw = val_str(obj.get("title"));
        let title = if title_raw.trim().is_empty() {
            id.clone()
        } else {
            title_raw
        };
        let mt_raw = val_str(obj.get("mediatype"));
        let mediatype = if mt_raw.trim().is_empty() {
            "other".to_string()
        } else {
            mt_raw
        };
        let year_str = val_str(obj.get("year"));
        let year = year_str
            .chars()
            .take(4)
            .collect::<String>()
            .parse::<i32>()
            .unwrap_or(0);

        let doc = ArchiveItem {
            identifier: id,
            title,
            mediatype,
            creator: val_str(obj.get("creator")),
            description: strip_html(&val_str(obj.get("description"))),
            year,
            downloads: val_i64(obj.get("downloads")),
            item_size: val_i64(obj.get("item_size")),
            avg_rating: val_f64(obj.get("avg_rating")),
            num_reviews: val_i64(obj.get("num_reviews")) as i32,
            formats,
            content_formats,
            collections: val_str_list(obj.get("collection")),
            score: ScoreBreakdown::default(),
        };
        items.push(score_item(doc, query));
    }

    serde_json::to_string(&SearchParseResponse { num_found, items })
        .unwrap_or_else(|_| r#"{"numFound":0,"items":[]}"#.to_string())
}

fn url_encode_segment(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for b in s.as_bytes() {
        let ch = *b;
        if ch.is_ascii_alphanumeric() || matches!(ch, b'-' | b'_' | b'.' | b'*') {
            out.push(ch as char);
        } else if ch == b' ' {
            out.push_str("%20");
        } else {
            out.push('%');
            out.push_str(&format!("{:02X}", ch));
        }
    }
    out
}

fn build_download_url(identifier: &str, file_name: &str) -> String {
    let safe_path = file_name
        .split('/')
        .map(url_encode_segment)
        .collect::<Vec<_>>()
        .join("/");
    format!(
        "https://archive.org/download/{}/{}",
        url_encode_segment(identifier),
        safe_path
    )
}

fn classify_file_category(name: &str, format: &str) -> &'static str {
    let ext = name
        .rsplit('.')
        .next()
        .filter(|_| name.contains('.'))
        .unwrap_or("")
        .to_ascii_lowercase();
    if is_subtitle_fmt(format) || matches!(ext.as_str(), "srt" | "vtt" | "ass" | "ssa" | "sub") {
        return "SUBTITLES";
    }
    if is_hq_video(format)
        || matches!(
            ext.as_str(),
            "mp4" | "mpeg4" | "mkv" | "avi" | "mov" | "ogv" | "webm" | "mpg" | "mpeg" | "m4v" | "flv" | "wmv" | "m2ts" | "mts" | "ts" | "vob" | "iso" | "img"
        )
    {
        return "VIDEO";
    }
    if is_lossless_audio(format)
        || is_std_audio(format)
        || matches!(
            ext.as_str(),
            "flac" | "mp3" | "ogg" | "oga" | "wav" | "m4a" | "aac" | "shn" | "ape" | "opus" | "aiff" | "dts" | "dtshd" | "ac3" | "eac3" | "mka"
        )
    {
        return "AUDIO";
    }
    if matches!(
        ext.as_str(),
        "jpg" | "jpeg" | "png" | "webp" | "gif" | "tif" | "tiff" | "bmp" | "jp2"
    ) || format.contains("JPEG")
        || format.contains("PNG")
    {
        return "IMAGES";
    }
    if is_metadata_fmt(format) || matches!(ext.as_str(), "xml" | "sqlite" | "torrent" | "mrc") {
        return "METADATA";
    }
    "DOCS_ARCHIVES"
}

fn parse_duration_seconds(len: &str) -> i32 {
    let s = len.trim();
    if s.is_empty() {
        return -1;
    }
    if s.contains(':') {
        let parts: Vec<f64> = s
            .split(':')
            .filter_map(|p| p.trim().parse::<f64>().ok())
            .collect();
        return match parts.len() {
            3 => (parts[0] * 3600.0 + parts[1] * 60.0 + parts[2]).round() as i32,
            2 => (parts[0] * 60.0 + parts[1]).round() as i32,
            _ => -1,
        };
    }
    match s.parse::<f64>() {
        Ok(v) if v > 0.0 => v.round() as i32,
        _ => -1,
    }
}

fn format_duration(sec: i32) -> String {
    if sec <= 0 {
        return String::new();
    }
    let h = sec / 3600;
    let m = (sec % 3600) / 60;
    let s = sec % 60;
    if h > 0 {
        format!("{}:{:02}:{:02}", h, m, s)
    } else {
        format!("{}:{:02}", m, s)
    }
}

pub fn parse_metadata_files_json(raw_json: &str, identifier: &str) -> Result<String, String> {
    let root: Value = serde_json::from_str(raw_json).map_err(|e| e.to_string())?;
    if root.get("is_dark").and_then(|v| v.as_str()) == Some("true") {
        return Err("Item is unavailable/dark on Archive.org".to_string());
    }
    let files_arr = root
        .get("files")
        .and_then(|f| f.as_array())
        .cloned()
        .unwrap_or_default();

    let mut out = Vec::with_capacity(files_arr.len());
    for el in files_arr {
        let obj = match el.as_object() {
            Some(o) => o,
            None => continue,
        };
        let name = val_str(obj.get("name"));
        if name.trim().is_empty() {
            continue;
        }
        let fmt_raw = val_str(obj.get("format"));
        let format = if fmt_raw.trim().is_empty() {
            "Unknown".to_string()
        } else {
            fmt_raw
        };
        let src_raw = val_str(obj.get("source"));
        let source = if src_raw.trim().is_empty() {
            "unknown".to_string()
        } else {
            src_raw
        };
        let size_bytes = val_i64(obj.get("size"));
        let width = val_i64(obj.get("width")) as i32;
        let height = val_i64(obj.get("height")) as i32;
        let raw_len = val_str(obj.get("length"));
        let dur_sec = parse_duration_seconds(&raw_len);
        let dur_label = format_duration(dur_sec);
        let br_raw = val_str(obj.get("bitrate"));
        let bitrate = if br_raw.trim().is_empty() {
            String::new()
        } else {
            format!("{} kbps", br_raw.trim())
        };
        let category = classify_file_category(&name, &format).to_string();
        let download_url = build_download_url(identifier, &name);

        out.push(ArchiveFile {
            name,
            format,
            source,
            size_bytes,
            width,
            height,
            duration_sec: dur_sec,
            duration_label: dur_label,
            bitrate,
            md5: val_str(obj.get("md5")),
            category,
            download_url,
            title: val_str(obj.get("title")),
        });
    }
    serde_json::to_string(&out).map_err(|e| e.to_string())
}

pub fn parse_m3u_json(text: &str) -> String {
    let mut tracks = Vec::new();
    let mut pending_title = String::new();
    let mut pending_dur: i32 = -1;
    let mut pending_logo = String::new();

    for raw in text.lines() {
        let line = raw.trim();
        if line.is_empty() {
            continue;
        }
        if line.len() >= 8 && line[..8].eq_ignore_ascii_case("#EXTINF:") {
            let after = &line[8..];
            let (meta_part, title_part) = match after.find(',') {
                Some(idx) => (&after[..idx], after[idx + 1..].trim()),
                None => (after, ""),
            };
            pending_title = title_part.to_string();
            pending_dur = meta_part
                .split_whitespace()
                .next()
                .and_then(|s| s.parse::<i32>().ok())
                .unwrap_or(-1);
            pending_logo = if let Some(start) = meta_part.find("tvg-logo=\"") {
                let rest = &meta_part[start + 10..];
                rest.find('"').map(|end| rest[..end].to_string()).unwrap_or_default()
            } else {
                String::new()
            };
        } else if !line.starts_with('#') {
            let clean_no_q = line.split('?').next().unwrap_or(line);
            let file_part = clean_no_q.rsplit('/').next().unwrap_or(clean_no_q);
            let fallback = file_part
                .rsplit_once('.')
                .map(|(b, _)| b)
                .unwrap_or(file_part);
            let title = if !pending_title.trim().is_empty() {
                pending_title.clone()
            } else if !fallback.trim().is_empty() {
                fallback.to_string()
            } else {
                format!("Stream {}", tracks.len() + 1)
            };
            let ext = clean_no_q
                .rsplit_once('.')
                .map(|(_, e)| e.to_ascii_uppercase())
                .unwrap_or_default();
            let is_audio = matches!(
                ext.as_str(),
                "MP3" | "FLAC" | "OGG" | "OGA" | "WAV" | "M4A" | "OPUS" | "DTS" | "AC3" | "MKA"
            );
            let fmt = match ext.as_str() {
                "MKV" | "MP4" | "M4V" | "WEBM" | "AVI" | "MOV" | "M3U8" | "ISO" | "IMG"
                | "VOB" | "M2TS" | "TS" | "FLAC" | "WAV" | "MP3" | "OGG" | "M4A" | "OPUS" => ext,
                _ => {
                    if is_audio {
                        "Audio".to_string()
                    } else {
                        "Video".to_string()
                    }
                }
            };
            tracks.push(BucketTrack {
                id: format!("m3u_{}", tracks.len()),
                title,
                url: line.to_string(),
                duration_sec: pending_dur,
                format: fmt,
                category: if is_audio {
                    "AUDIO".to_string()
                } else {
                    "VIDEO".to_string()
                },
                source: String::new(),
                identifier: String::new(),
                logo_url: pending_logo.clone(),
                subtitle_urls: vec![],
            });
            pending_title.clear();
            pending_dur = -1;
            pending_logo.clear();
        }
    }

    serde_json::to_string(&tracks).unwrap_or_else(|_| "[]".to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_search_and_m3u() {
        let sample = r#"{"response":{"numFound":1,"docs":[{"identifier":"Nosferatu1922","title":"Nosferatu (1922)","mediatype":"movies","downloads":50000,"format":["Matroska","SubRip"],"item_size":1800000000}]}}"#;
        let out = parse_and_score_search_json(sample, "nosferatu 1922");
        let parsed: SearchParseResponse = serde_json::from_str(&out).unwrap();
        assert_eq!(parsed.num_found, 1);
        assert_eq!(parsed.items[0].identifier, "Nosferatu1922");
        assert!(parsed.items[0].score.total > 50.0);

        let m3u = "#EXTM3U\n#EXTINF:5514,Nosferatu (1922)\nhttps://archive.org/download/Nosferatu1922/Nosferatu.mpeg4\n";
        let tr: Vec<BucketTrack> = serde_json::from_str(&parse_m3u_json(m3u)).unwrap();
        assert_eq!(tr.len(), 1);
        assert_eq!(tr[0].duration_sec, 5514);
    }
}
