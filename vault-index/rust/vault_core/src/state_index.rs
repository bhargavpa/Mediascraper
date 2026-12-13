use crate::models::{BucketTrack, FolderSearchMatchWire, MediaFolder, PersistedVaultState, StreamBucket};
use std::collections::{HashMap, HashSet, VecDeque};
use std::fs;
use std::path::Path;
use std::sync::{OnceLock, RwLock};

#[derive(Debug, Clone)]
struct IndexedTrack {
    folder_id: String,
    folder_name: String,
    folder_path: String,
    haystack_low: String,
    is_original: bool,
    is_surround: bool,
    is_atmos: bool,
    is_dts: bool,
    is_dolby: bool,
    is_flac_pcm: bool,
    track: BucketTrack,
}

#[derive(Default)]
struct FolderIndexState {
    folders_by_id: HashMap<String, MediaFolder>,
    children_by_parent: HashMap<Option<String>, Vec<String>>,
    tracks: Vec<IndexedTrack>,
    subtree_counts: HashMap<String, usize>,
}

static INDEX_CACHE: OnceLock<RwLock<FolderIndexState>> = OnceLock::new();

fn index_lock() -> &'static RwLock<FolderIndexState> {
    INDEX_CACHE.get_or_init(|| RwLock::new(FolderIndexState::default()))
}

fn build_folder_path(by_id: &HashMap<String, &MediaFolder>, folder_id: &str) -> String {
    let mut names = Vec::new();
    let mut visited = HashSet::new();
    let mut cur = Some(folder_id.to_string());
    while let Some(id) = cur {
        if !visited.insert(id.clone()) {
            break;
        }
        if let Some(f) = by_id.get(&id) {
            names.push(f.name.clone());
            cur = f.parent_id.clone();
        } else {
            break;
        }
    }
    names.reverse();
    names.join(" / ")
}

fn rebuild_index(folders: &[MediaFolder]) {
    let by_id_ref: HashMap<String, &MediaFolder> = folders.iter().map(|f| (f.id.clone(), f)).collect();
    let mut folders_by_id = HashMap::with_capacity(folders.len());
    let mut children_by_parent: HashMap<Option<String>, Vec<String>> = HashMap::new();

    for f in folders {
        folders_by_id.insert(f.id.clone(), f.clone());
        children_by_parent.entry(f.parent_id.clone()).or_default().push(f.id.clone());
    }

    let mut tracks = Vec::new();
    for f in folders {
        if f.tracks.is_empty() {
            continue;
        }
        let path_label = build_folder_path(&by_id_ref, &f.id);
        for t in &f.tracks {
            let fmt_title = format!("{} {}", t.format, t.title).to_ascii_lowercase();
            let hay = format!(
                "{} {} {} {} {}",
                t.title, t.format, t.identifier, t.source, path_label
            )
            .to_lowercase();
            let is_orig = t.source.eq_ignore_ascii_case("original");
            let is_atmos = fmt_title.contains("atmos") || fmt_title.contains("truehd");
            let is_dts = fmt_title.contains("dts");
            let is_dolby = fmt_title.contains("dolby")
                || fmt_title.contains("dd+")
                || fmt_title.contains("ac3")
                || fmt_title.contains("eac3");
            let is_flac_pcm = fmt_title.contains("flac")
                || fmt_title.contains("pcm")
                || fmt_title.contains("lpcm")
                || fmt_title.contains("wav");
            let is_surround = fmt_title.contains("5.1")
                || fmt_title.contains("7.1")
                || fmt_title.contains("6ch")
                || fmt_title.contains("8ch")
                || fmt_title.contains("5ch")
                || fmt_title.contains("surround")
                || is_atmos
                || is_dts
                || is_dolby;

            tracks.push(IndexedTrack {
                folder_id: f.id.clone(),
                folder_name: f.name.clone(),
                folder_path: path_label.clone(),
                haystack_low: hay,
                is_original: is_orig,
                is_surround,
                is_atmos,
                is_dts,
                is_dolby,
                is_flac_pcm,
                track: t.clone(),
            });
        }
    }

    // Compute subtree counts
    let mut subtree_counts = HashMap::with_capacity(folders.len());
    for f in folders {
        let mut total = 0usize;
        let mut seen = HashSet::new();
        let mut queue = VecDeque::new();
        queue.push_back(f.id.clone());
        while let Some(cid) = queue.pop_front() {
            if !seen.insert(cid.clone()) {
                continue;
            }
            if let Some(node) = folders_by_id.get(&cid) {
                total += node.tracks.len();
            }
            if let Some(kids) = children_by_parent.get(&Some(cid)) {
                for k in kids {
                    queue.push_back(k.clone());
                }
            }
        }
        subtree_counts.insert(f.id.clone(), total);
    }

    if let Ok(mut guard) = index_lock().write() {
        *guard = FolderIndexState {
            folders_by_id,
            children_by_parent,
            tracks,
            subtree_counts,
        };
    }
}

fn write_atomic(path: &Path, contents: &str) -> Result<(), String> {
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent).map_err(|e| e.to_string())?;
    }
    let tmp = path.with_extension("json.tmp");
    fs::write(&tmp, contents.as_bytes()).map_err(|e| e.to_string())?;
    fs::rename(&tmp, path).map_err(|e| e.to_string())?;
    Ok(())
}

pub fn load_and_seed_state(
    state_path: &str,
    curated_json: &str,
    target_seed_version: i32,
) -> Result<String, String> {
    let path = Path::new(state_path);
    let mut state: PersistedVaultState = if path.exists() {
        let raw = fs::read_to_string(path).unwrap_or_default();
        serde_json::from_str(&raw).unwrap_or_default()
    } else {
        PersistedVaultState::default()
    };

    let mut dirty = false;
    if state.buckets.is_empty() {
        state.buckets.push(StreamBucket {
            id: "default".to_string(),
            name: "My TV Bucket".to_string(),
            slug: "my-tv-bucket".to_string(),
            tracks: vec![],
        });
        state.active_bucket_id = "default".to_string();
        dirty = true;
    }

    if state.curated_seed_version < target_seed_version && !curated_json.trim().is_empty() {
        if let Ok(curated) = serde_json::from_str::<Vec<MediaFolder>>(curated_json) {
            if !curated.is_empty() {
                let curated_ids: HashSet<String> = curated.iter().map(|f| f.id.clone()).collect();
                let custom: Vec<MediaFolder> = state
                    .folders
                    .into_iter()
                    .filter(|f| !curated_ids.contains(&f.id) && !f.id.starts_with("curated_"))
                    .collect();
                let mut combined = curated;
                combined.extend(custom);
                state.folders = combined;
                state.curated_seed_version = target_seed_version;
                dirty = true;
            }
        }
    }

    rebuild_index(&state.folders);
    let encoded = serde_json::to_string(&state).map_err(|e| e.to_string())?;
    if dirty {
        let _ = write_atomic(path, &encoded);
    }
    Ok(encoded)
}

pub fn save_state_json(state_path: &str, state_json: &str) -> Result<(), String> {
    let state: PersistedVaultState =
        serde_json::from_str(state_json).map_err(|e| e.to_string())?;
    rebuild_index(&state.folders);
    write_atomic(Path::new(state_path), state_json)
}

pub fn folder_subtree_counts_json() -> String {
    let guard = match index_lock().read() {
        Ok(g) => g,
        Err(_) => return "{}".to_string(),
    };
    serde_json::to_string(&guard.subtree_counts).unwrap_or_else(|_| "{}".to_string())
}

pub fn search_folders_json(
    root_folder_id: Option<&str>,
    query: &str,
    type_filter: &str,
    source_filter: &str,
    audio_filter: &str,
) -> String {
    let guard = match index_lock().read() {
        Ok(g) => g,
        Err(_) => return "[]".to_string(),
    };

    let scoped_ids: Option<HashSet<String>> = root_folder_id.map(|root| {
        let mut ids = HashSet::new();
        let mut queue = VecDeque::new();
        queue.push_back(root.to_string());
        while let Some(cur) = queue.pop_front() {
            if !ids.insert(cur.clone()) {
                continue;
            }
            if let Some(kids) = guard.children_by_parent.get(&Some(cur)) {
                for k in kids {
                    queue.push_back(k.clone());
                }
            }
        }
        ids
    });

    let tokens: Vec<String> = query
        .trim()
        .to_lowercase()
        .split_whitespace()
        .filter(|s| !s.is_empty())
        .map(|s| s.to_string())
        .collect();

    let mut matches = Vec::new();
    for entry in &guard.tracks {
        if let Some(ref ids) = scoped_ids {
            if !ids.contains(&entry.folder_id) {
                continue;
            }
        }
        let type_ok = match type_filter {
            "VIDEO" => entry.track.category == "VIDEO",
            "AUDIO" => entry.track.category == "AUDIO",
            "OTHER" => entry.track.category != "VIDEO" && entry.track.category != "AUDIO",
            _ => true,
        };
        if !type_ok {
            continue;
        }
        let src_ok = match source_filter {
            "ORIGINAL" => entry.is_original,
            "DERIVATIVE" => !entry.is_original,
            _ => true,
        };
        if !src_ok {
            continue;
        }
        let aud_ok = match audio_filter {
            "SURROUND_51_PLUS" => entry.is_surround,
            "ATMOS_TRUEHD" => entry.is_atmos,
            "DTS" => entry.is_dts,
            "DOLBY" => entry.is_dolby,
            "FLAC_PCM" => entry.is_flac_pcm,
            _ => true,
        };
        if !aud_ok {
            continue;
        }
        if !tokens.is_empty() && !tokens.iter().all(|tok| entry.haystack_low.contains(tok)) {
            continue;
        }
        matches.push(FolderSearchMatchWire {
            folder_id: entry.folder_id.clone(),
            folder_name: entry.folder_name.clone(),
            folder_path: entry.folder_path.clone(),
            track: entry.track.clone(),
        });
    }

    serde_json::to_string(&matches).unwrap_or_else(|_| "[]".to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn seed_and_search_index_preserves_custom_data() {
        let dir = std::env::temp_dir().join(format!("vault_rust_test_{}", std::process::id()));
        let _ = fs::create_dir_all(&dir);
        let state_file = dir.join("state.json");
        let existing = r#"{"buckets":[{"id":"b1","name":"Keep Me","slug":"keep","tracks":[{"id":"x","title":"MySong","url":"https://x","category":"VIDEO"}]}],"activeBucketId":"b1","curatedSeedVersion":0}"#;
        fs::write(&state_file, existing).unwrap();

        let curated = r#"[
          {"id":"curated_root_video","name":"Video Songs","parentId":null,"tracks":[]},
          {"id":"curated_video_hindi","name":"Hindi","parentId":"curated_root_video","tracks":[
            {"id":"c1","title":"Deewani Mastani — Bajirao","url":"https://archive.org/download/test/1.mkv","format":"Dolby Digital / AC3 (5.1)","category":"VIDEO","source":"original"},
            {"id":"c2","title":"Derivative Clip","url":"https://archive.org/download/test/2.mp4","format":"AAC (2.0)","category":"VIDEO","source":"derivative"}
          ]}
        ]"#;

        let out_json = load_and_seed_state(state_file.to_str().unwrap(), curated, 2).unwrap();
        let parsed: PersistedVaultState = serde_json::from_str(&out_json).unwrap();
        assert_eq!(parsed.buckets[0].name, "Keep Me");
        assert_eq!(parsed.curated_seed_version, 2);
        assert_eq!(parsed.folders.len(), 2);

        let counts: HashMap<String, usize> =
            serde_json::from_str(&folder_subtree_counts_json()).unwrap();
        assert_eq!(counts.get("curated_root_video").copied(), Some(2));

        let res_json = search_folders_json(
            Some("curated_root_video"),
            "deewani",
            "VIDEO",
            "ORIGINAL",
            "DOLBY",
        );
        let matches: Vec<FolderSearchMatchWire> = serde_json::from_str(&res_json).unwrap();
        assert_eq!(matches.len(), 1);
        assert_eq!(matches[0].folder_path, "Video Songs / Hindi");

        let _ = fs::remove_dir_all(&dir);
    }
}
