use serde::{Deserialize, Serialize};
use std::collections::HashMap;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ScoreBreakdown {
    #[serde(default)]
    pub total: f64,
    #[serde(default, rename = "match")]
    pub match_score: f64,
    #[serde(default)]
    pub quality: f64,
    #[serde(default)]
    pub popularity: f64,
}

impl Default for ScoreBreakdown {
    fn default() -> Self {
        Self {
            total: 0.0,
            match_score: 0.0,
            quality: 0.0,
            popularity: 0.0,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ArchiveItem {
    pub identifier: String,
    #[serde(default)]
    pub title: String,
    #[serde(default = "default_movies")]
    pub mediatype: String,
    #[serde(default)]
    pub creator: String,
    #[serde(default)]
    pub description: String,
    #[serde(default)]
    pub year: i32,
    #[serde(default)]
    pub downloads: i64,
    #[serde(default)]
    pub item_size: i64,
    #[serde(default)]
    pub avg_rating: f64,
    #[serde(default)]
    pub num_reviews: i32,
    #[serde(default)]
    pub formats: Vec<String>,
    #[serde(default)]
    pub content_formats: Vec<String>,
    #[serde(default)]
    pub collections: Vec<String>,
    #[serde(default)]
    pub score: ScoreBreakdown,
}

fn default_movies() -> String {
    "movies".to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ArchiveFile {
    pub name: String,
    #[serde(default = "default_unknown")]
    pub format: String,
    #[serde(default = "default_unknown_low")]
    pub source: String,
    #[serde(default)]
    pub size_bytes: i64,
    #[serde(default)]
    pub width: i32,
    #[serde(default)]
    pub height: i32,
    #[serde(default = "default_neg_one")]
    pub duration_sec: i32,
    #[serde(default)]
    pub duration_label: String,
    #[serde(default)]
    pub bitrate: String,
    #[serde(default)]
    pub md5: String,
    #[serde(default = "default_docs_category")]
    pub category: String,
    #[serde(default)]
    pub download_url: String,
    #[serde(default)]
    pub title: String,
}

fn default_unknown() -> String {
    "Unknown".to_string()
}
fn default_unknown_low() -> String {
    "unknown".to_string()
}
fn default_neg_one() -> i32 {
    -1
}
fn default_docs_category() -> String {
    "DOCS_ARCHIVES".to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BucketTrack {
    pub id: String,
    pub title: String,
    pub url: String,
    #[serde(default = "default_neg_one")]
    pub duration_sec: i32,
    #[serde(default = "default_stream")]
    pub format: String,
    #[serde(default = "default_video_cat")]
    pub category: String,
    #[serde(default)]
    pub source: String,
    #[serde(default)]
    pub identifier: String,
    #[serde(default)]
    pub logo_url: String,
    #[serde(default)]
    pub subtitle_urls: Vec<String>,
}

fn default_stream() -> String {
    "Stream".to_string()
}
fn default_video_cat() -> String {
    "VIDEO".to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StreamBucket {
    pub id: String,
    pub name: String,
    pub slug: String,
    #[serde(default)]
    pub tracks: Vec<BucketTrack>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MediaFolder {
    pub id: String,
    pub name: String,
    #[serde(default)]
    pub parent_id: Option<String>,
    #[serde(default)]
    pub tracks: Vec<BucketTrack>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TvSettings {
    #[serde(default = "default_player")]
    pub default_player: String,
    #[serde(default = "default_passthrough")]
    pub passthrough_mode: String,
    #[serde(default = "default_lan_m3u8")]
    pub preferred_lan_m3u8_url: String,
    #[serde(default)]
    pub deep_scrape_enabled: bool,
    #[serde(default = "default_true")]
    pub use_stream_booster_proxy: bool,
    #[serde(default = "default_theme_mode")]
    pub theme_mode: String,
    #[serde(default)]
    pub dynamic_color: bool,
    #[serde(default = "default_view_mode")]
    pub view_mode: String,
}

fn default_player() -> String {
    "LIBVLC".to_string()
}
fn default_passthrough() -> String {
    "AUTO_PASSTHROUGH".to_string()
}
fn default_lan_m3u8() -> String {
    "https://vaultindex.vercel.app/hindi-video-songs-dolby-dts.m3u8".to_string()
}
fn default_true() -> bool {
    true
}
fn default_theme_mode() -> String {
    "DARK".to_string()
}
fn default_view_mode() -> String {
    "GRID".to_string()
}

impl Default for TvSettings {
    fn default() -> Self {
        Self {
            default_player: default_player(),
            passthrough_mode: default_passthrough(),
            preferred_lan_m3u8_url: default_lan_m3u8(),
            deep_scrape_enabled: false,
            use_stream_booster_proxy: true,
            theme_mode: default_theme_mode(),
            dynamic_color: false,
            view_mode: default_view_mode(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PersistedVaultState {
    #[serde(default = "default_buckets")]
    pub buckets: Vec<StreamBucket>,
    #[serde(default = "default_bucket_id")]
    pub active_bucket_id: String,
    #[serde(default)]
    pub folders: Vec<MediaFolder>,
    #[serde(default)]
    pub active_folder_id: Option<String>,
    #[serde(default)]
    pub curated_seed_version: i32,
    #[serde(default)]
    pub favorites: Vec<ArchiveItem>,
    #[serde(default)]
    pub recent_searches: Vec<String>,
    #[serde(default)]
    pub resume_positions_ms: HashMap<String, i64>,
    #[serde(default)]
    pub settings: TvSettings,
}

fn default_buckets() -> Vec<StreamBucket> {
    vec![StreamBucket {
        id: "default".to_string(),
        name: "My TV Bucket".to_string(),
        slug: "my-tv-bucket".to_string(),
        tracks: vec![],
    }]
}
fn default_bucket_id() -> String {
    "default".to_string()
}

impl Default for PersistedVaultState {
    fn default() -> Self {
        Self {
            buckets: default_buckets(),
            active_bucket_id: default_bucket_id(),
            folders: vec![],
            active_folder_id: None,
            curated_seed_version: 0,
            favorites: vec![],
            recent_searches: vec![],
            resume_positions_ms: HashMap::new(),
            settings: TvSettings::default(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FolderSearchMatchWire {
    pub folder_id: String,
    pub folder_name: String,
    pub folder_path: String,
    pub track: BucketTrack,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SearchParseResponse {
    pub num_found: i64,
    pub items: Vec<ArchiveItem>,
}
