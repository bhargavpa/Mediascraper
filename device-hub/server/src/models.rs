use serde::{Deserialize, Serialize};
use std::collections::HashMap;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "snake_case")]
pub enum DeviceStatus {
    Online,
    Offline,
    Unauthorized,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DeviceRecord {
    pub id: String,
    pub serial: String,
    pub adb_target: String,
    pub ip: String,
    pub port: u16,
    pub friendly_name: String,
    pub custom_alias: Option<String>,
    pub device_kind: String, // tv, stb, stick, phone, tablet, generic
    pub manufacturer: String,
    pub model: String,
    pub brand: String,
    pub status: DeviceStatus,
    pub first_seen_ms: u64,
    pub last_seen_ms: u64,
    pub last_inspected_ms: u64,
    pub specs: Option<HardwareSoftwareSpecs>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct HardwareSoftwareSpecs {
    // Identity & OS
    pub android_version: String,
    pub sdk_int: u32,
    pub security_patch: String,
    pub build_id: String,
    pub fingerprint: String,
    pub kernel: String,
    pub bootloader: String,
    pub selinux: String,
    pub verified_boot: String,
    pub device_codename: String,
    pub board: String,
    pub soc_platform: String,
    pub primary_abi: String,
    pub supported_abis: Vec<String>,
    pub uptime_seconds: u64,
    pub uptime_label: String,
    pub widevine_level: String,

    // CPU & GPU & Thermals
    pub cpu_model: String,
    pub cpu_cores: u32,
    pub cpu_min_mhz: u32,
    pub cpu_max_mhz: u32,
    pub cpu_cur_mhz: u32,
    pub cpu_features: String,
    pub gpu_vendor: String,
    pub gpu_renderer: String,
    pub gles_version: String,
    pub vulkan_supported: bool,
    pub thermals: Vec<ThermalSensor>,

    // Memory & Storage
    pub ram_total_mb: u64,
    pub ram_available_mb: u64,
    pub ram_used_mb: u64,
    pub zram_swap_total_mb: u64,
    pub storage_internal_total_gb: f64,
    pub storage_internal_free_gb: f64,
    pub storage_internal_used_gb: f64,
    pub external_storages: Vec<StorageMount>,

    // Display & Audio Capabilities
    pub display_width: u32,
    pub display_height: u32,
    pub display_density_dpi: u32,
    pub current_refresh_hz: f32,
    pub supported_modes: Vec<String>,
    pub hdr_capabilities: Vec<String>,
    pub audio_bitstream_formats: Vec<String>,
    pub hardware_video_decoders: Vec<String>,

    // Network
    pub network_interface: String,
    pub wifi_ssid: String,
    pub wifi_rssi_dbm: Option<i32>,
    pub wifi_link_mbps: Option<u32>,
    pub wifi_freq_mhz: Option<u32>,
    pub mac_address: String,
    pub dns_servers: Vec<String>,

    // Power & Raw Props
    pub power_source: String,
    pub battery_level: Option<u32>,
    pub installed_apps: Vec<InstalledApp>,
    pub key_props: HashMap<String, String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ThermalSensor {
    pub zone: String,
    pub temp_c: f32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StorageMount {
    pub mount: String,
    pub total_gb: f64,
    pub free_gb: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InstalledApp {
    pub package_name: String,
    pub label: String,
    pub version_name: String,
    pub version_code: u64,
    pub is_system: bool,
    pub apk_path: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ApkPackageEntry {
    pub id: String,
    pub file_name: String,
    pub file_path: String,
    pub source_dir: String,
    pub size_bytes: u64,
    pub modified_ms: u64,
    pub app_name: String,
    pub package_name: String,
    pub version_name: String,
    pub version_code: u64,
    pub abis: Vec<String>,
    pub is_tv_banner: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct InstallResult {
    pub device_id: String,
    pub device_name: String,
    pub apk_id: String,
    pub apk_name: String,
    pub success: bool,
    pub message: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(tag = "event", content = "data")]
#[serde(rename_all = "snake_case")]
pub enum HubEvent {
    ScanStarted {
        subnets: Vec<String>,
    },
    ScanProgress {
        stage: String,
        found_ports: usize,
    },
    ScanCompleted {
        duration_ms: u64,
        online_count: usize,
        total_known: usize,
    },
    DevicesUpdated,
    DeviceInspected {
        device_id: String,
    },
    InstallProgress {
        device_id: String,
        device_name: String,
        apk_name: String,
        status: String,
        success: Option<bool>,
    },
}
