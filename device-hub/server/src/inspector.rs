use crate::adb::run_adb;
use crate::models::{HardwareSoftwareSpecs, InstalledApp, StorageMount, ThermalSensor};
use std::collections::{BTreeSet, HashMap};

const BATCH_PROBE_SCRIPT: &str = r#"
echo "===PROPS==="
getprop
echo "===UNAME==="
uname -a
echo "===UPTIME==="
cat /proc/uptime 2>/dev/null
echo "===SELINUX==="
getenforce 2>/dev/null
echo "===CPUINFO==="
cat /proc/cpuinfo 2>/dev/null
echo "===CPUFREQ==="
cat /sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_min_freq 2>/dev/null
echo ","
cat /sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq 2>/dev/null
echo ","
cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq 2>/dev/null
echo "===MEMINFO==="
head -n 20 /proc/meminfo 2>/dev/null
echo "===DF==="
df -k /data /storage/emulated 2>/dev/null
echo "===THERMAL==="
for z in /sys/class/thermal/thermal_zone*; do
  [ -r "$z/type" ] && [ -r "$z/temp" ] && echo "$(cat "$z/type" 2>/dev/null)=$(cat "$z/temp" 2>/dev/null)"
done
echo "===WM==="
wm size 2>/dev/null
wm density 2>/dev/null
echo "===DISPLAY==="
dumpsys display 2>/dev/null | grep -E "mDisplayInfo|DisplayModeRecord|supportedModes|hdrCapabilities|supportedHdrTypes|mActiveMode|DisplayDeviceInfo" | head -n 40
echo "===GPU==="
dumpsys SurfaceFlinger 2>/dev/null | grep -iE "GLES:|Vulkan" | head -n 10
echo "===VULKAN==="
pm has-feature android.hardware.vulkan.level 2>/dev/null
echo "===DRM==="
dumpsys media.drm 2>/dev/null | grep -iE "securityLevel|Widevine|HDCP|maxHdcpLevel" | head -n 20
echo "===AUDIO==="
dumpsys media.audio_policy 2>/dev/null | grep -iE "encoding|channel|hdmi|audio_hw|formats" | head -n 50
echo "===CODECS==="
dumpsys media.codec 2>/dev/null | grep -iE "c2\.|OMX\." | head -n 60
echo "===NET==="
ip -4 addr show 2>/dev/null | grep -E "inet |^[0-9]+:"
ip link show 2>/dev/null | grep -E "link/ether|^[0-9]+:"
dumpsys wifi 2>/dev/null | grep -iE "mWifiInfo|SSID:|RSSI:|Link speed|Frequency:" | head -n 15
getprop dhcp.wlan0.dns1; getprop dhcp.eth0.dns1; getprop net.dns1; getprop net.dns2
echo "===BATTERY==="
dumpsys battery 2>/dev/null | grep -E "AC powered|USB powered|level"
echo "===APPS==="
pm list packages -3 -f 2>/dev/null
echo "===END==="
"#;

pub async fn inspect_device(adb_bin: &str, target: &str) -> Result<HardwareSoftwareSpecs, String> {
    let raw = run_adb(adb_bin, &["-s", target, "shell", BATCH_PROBE_SCRIPT], 12).await?;
    Ok(parse_batch_probe(&raw))
}

pub fn parse_batch_probe(raw: &str) -> HardwareSoftwareSpecs {
    let mut sections: HashMap<String, String> = HashMap::new();
    let mut cur_name = String::new();
    let mut cur_buf = String::new();

    for line in raw.lines() {
        let trimmed = line.trim();
        if trimmed.starts_with("===") && trimmed.ends_with("===") && trimmed.len() > 6 {
            if !cur_name.is_empty() {
                sections.insert(cur_name.clone(), cur_buf.clone());
            }
            cur_name = trimmed.trim_matches('=').to_string();
            cur_buf.clear();
        } else if !cur_name.is_empty() {
            cur_buf.push_str(line);
            cur_buf.push('\n');
        }
    }
    if !cur_name.is_empty() {
        sections.insert(cur_name, cur_buf);
    }

    let mut s = HardwareSoftwareSpecs::default();

    // 1. Props
    let mut all_props: HashMap<String, String> = HashMap::new();
    if let Some(p) = sections.get("PROPS") {
        for line in p.lines() {
            if let Some((k_part, v_part)) = line.split_once("]: [") {
                let k = k_part.trim().trim_start_matches('[').to_string();
                let v = v_part.trim().trim_end_matches(']').to_string();
                if !k.is_empty() && !v.is_empty() {
                    all_props.insert(k, v);
                }
            }
        }
    }

    let prop = |key: &str| -> String { all_props.get(key).cloned().unwrap_or_default() };
    s.android_version = prop("ro.build.version.release");
    s.sdk_int = prop("ro.build.version.sdk").parse().unwrap_or(0);
    s.security_patch = prop("ro.build.version.security_patch");
    s.build_id = prop("ro.build.display.id");
    s.fingerprint = prop("ro.build.fingerprint");
    s.bootloader = prop("ro.bootloader");
    s.verified_boot = prop("ro.boot.verifiedbootstate");
    s.device_codename = prop("ro.product.device");
    s.board = prop("ro.product.board");
    s.soc_platform = first_non_empty(&[
        &prop("ro.board.platform"),
        &prop("ro.hardware"),
        &prop("ro.soc.model"),
    ]);
    s.primary_abi = prop("ro.product.cpu.abi");
    let abis_raw = first_non_empty(&[&prop("ro.product.cpu.abilist"), &s.primary_abi]);
    s.supported_abis = abis_raw
        .split(',')
        .map(|a| a.trim().to_string())
        .filter(|a| !a.is_empty())
        .collect();

    // Save selected readable technical properties for raw inspection
    for key in [
        "ro.product.manufacturer",
        "ro.product.model",
        "ro.product.brand",
        "ro.product.device",
        "ro.board.platform",
        "ro.hardware",
        "ro.build.version.release",
        "ro.build.version.sdk",
        "ro.build.version.security_patch",
        "ro.product.cpu.abilist",
        "ro.opengles.version",
        "ro.crypto.state",
        "ro.build.characteristics",
        "ro.treble.enabled",
        "ro.vndk.version",
    ] {
        if let Some(val) = all_props.get(key) {
            s.key_props.insert(key.to_string(), val.clone());
        }
    }

    s.kernel = sections.get("UNAME").map(|x| x.trim().to_string()).unwrap_or_default();
    s.selinux = sections.get("SELINUX").map(|x| x.trim().to_string()).unwrap_or_default();

    // 2. Uptime
    if let Some(up) = sections.get("UPTIME") {
        if let Some(first) = up.split_whitespace().next() {
            if let Ok(secs) = first.parse::<f64>() {
                let sec_u = secs as u64;
                s.uptime_seconds = sec_u;
                let days = sec_u / 86400;
                let hrs = (sec_u % 86400) / 3600;
                let mins = (sec_u % 3600) / 60;
                s.uptime_label = if days > 0 {
                    format!("{days}d {hrs}h {mins}m")
                } else {
                    format!("{hrs}h {mins}m")
                };
            }
        }
    }

    // 3. CPU
    if let Some(cpu) = sections.get("CPUINFO") {
        let mut cores = 0u32;
        for line in cpu.lines() {
            let l = line.trim();
            if l.starts_with("processor") && l.contains(':') {
                cores += 1;
            } else if s.cpu_model.is_empty()
                && (l.starts_with("Hardware") || l.starts_with("model name") || l.starts_with("Processor"))
            {
                if let Some((_, v)) = l.split_once(':') {
                    s.cpu_model = v.trim().to_string();
                }
            } else if s.cpu_features.is_empty() && l.starts_with("Features") {
                if let Some((_, v)) = l.split_once(':') {
                    s.cpu_features = v.trim().to_string();
                }
            }
        }
        s.cpu_cores = cores;
    }
    if s.cpu_model.is_empty() {
        s.cpu_model = s.soc_platform.clone();
    }
    if let Some(cf) = sections.get("CPUFREQ") {
        let nums: Vec<u32> = cf
            .replace('\n', "")
            .split(',')
            .filter_map(|p| p.trim().parse::<u32>().ok())
            .collect();
        if let Some(&min_khz) = nums.first() {
            s.cpu_min_mhz = min_khz / 1000;
        }
        if let Some(&max_khz) = nums.get(1) {
            s.cpu_max_mhz = max_khz / 1000;
        }
        if let Some(&cur_khz) = nums.get(2) {
            s.cpu_cur_mhz = cur_khz / 1000;
        }
    }

    // 4. Memory
    if let Some(mem) = sections.get("MEMINFO") {
        let mut mem_total_kb = 0u64;
        let mut mem_avail_kb = 0u64;
        let mut mem_free_kb = 0u64;
        let mut swap_kb = 0u64;
        for line in mem.lines() {
            let parts: Vec<&str> = line.split_whitespace().collect();
            if parts.len() >= 2 {
                let val = parts[1].parse::<u64>().unwrap_or(0);
                match parts[0] {
                    "MemTotal:" => mem_total_kb = val,
                    "MemAvailable:" => mem_avail_kb = val,
                    "MemFree:" => mem_free_kb = val,
                    "SwapTotal:" => swap_kb = val,
                    _ => {}
                }
            }
        }
        if mem_avail_kb == 0 {
            mem_avail_kb = mem_free_kb;
        }
        s.ram_total_mb = mem_total_kb / 1024;
        s.ram_available_mb = mem_avail_kb / 1024;
        s.ram_used_mb = s.ram_total_mb.saturating_sub(s.ram_available_mb);
        s.zram_swap_total_mb = swap_kb / 1024;
    }

    // 5. Storage (`df -k`)
    if let Some(df) = sections.get("DF") {
        for line in df.lines().skip(1) {
            let cols: Vec<&str> = line.split_whitespace().collect();
            if cols.len() >= 6 {
                let total_kb = cols[1].parse::<f64>().unwrap_or(0.0);
                let used_kb = cols[2].parse::<f64>().unwrap_or(0.0);
                let avail_kb = cols[3].parse::<f64>().unwrap_or(0.0);
                let mount = cols[5];
                if total_kb > 0.0 {
                    let total_gb = round2(total_kb / (1024.0 * 1024.0));
                    let free_gb = round2(avail_kb / (1024.0 * 1024.0));
                    let used_gb = round2(used_kb / (1024.0 * 1024.0));
                    if mount == "/data" || s.storage_internal_total_gb == 0.0 {
                        s.storage_internal_total_gb = total_gb;
                        s.storage_internal_free_gb = free_gb;
                        s.storage_internal_used_gb = used_gb;
                    } else {
                        s.external_storages.push(StorageMount {
                            mount: mount.to_string(),
                            total_gb,
                            free_gb,
                        });
                    }
                }
            }
        }
    }

    // 6. Thermals
    if let Some(th) = sections.get("THERMAL") {
        for line in th.lines() {
            if let Some((zone, val_s)) = line.split_once('=') {
                if let Ok(raw_t) = val_s.trim().parse::<f32>() {
                    let c = if raw_t > 200.0 { raw_t / 1000.0 } else { raw_t };
                    if (0.0..=130.0).contains(&c) {
                        s.thermals.push(ThermalSensor {
                            zone: zone.trim().to_string(),
                            temp_c: (c * 10.0).round() / 10.0,
                        });
                    }
                }
            }
        }
    }

    // 7. Display & HDR
    if let Some(wm) = sections.get("WM") {
        for line in wm.lines() {
            let l = line.trim();
            if let Some(sz) = l.strip_prefix("Physical size:").or_else(|| l.strip_prefix("Override size:")) {
                if let Some((w_s, h_s)) = sz.trim().split_once('x') {
                    s.display_width = w_s.trim().parse().unwrap_or(s.display_width);
                    s.display_height = h_s.trim().parse().unwrap_or(s.display_height);
                }
            } else if let Some(d) = l.strip_prefix("Physical density:").or_else(|| l.strip_prefix("Override density:")) {
                s.display_density_dpi = d.trim().parse().unwrap_or(s.display_density_dpi);
            }
        }
    }
    if let Some(disp) = sections.get("DISPLAY") {
        let lower = disp.to_lowercase();
        let mut hdrs = BTreeSet::new();
        if lower.contains("dolby") || lower.contains("hdr_type_dolby_vision") || lower.contains("type=1") {
            if lower.contains("dolby") {
                hdrs.insert("Dolby Vision".to_string());
            }
        }
        if lower.contains("hdr10+") || lower.contains("hdr10_plus") {
            hdrs.insert("HDR10+".to_string());
        }
        if lower.contains("hdr10") {
            hdrs.insert("HDR10".to_string());
        }
        if lower.contains("hlg") {
            hdrs.insert("HLG".to_string());
        }
        s.hdr_capabilities = hdrs.into_iter().collect();

        // Parse fps like "60.0" or "59.94"
        for token in disp.split(|c: char| c == ',' || c == ' ' || c == '}') {
            if let Some(val) = token.strip_prefix("fps=") {
                if let Ok(hz) = val.parse::<f32>() {
                    if s.current_refresh_hz == 0.0 && (20.0..=240.0).contains(&hz) {
                        s.current_refresh_hz = (hz * 100.0).round() / 100.0;
                    }
                }
            }
        }
        let mut modes = BTreeSet::new();
        for line in disp.lines() {
            if line.contains("width=") && line.contains("height=") && line.contains("fps=") {
                if let (Some(w), Some(h), Some(fps)) = (
                    extract_kv_num(line, "width="),
                    extract_kv_num(line, "height="),
                    extract_kv_str(line, "fps="),
                ) {
                    modes.insert(format!("{w}×{h} @ {fps}Hz"));
                }
            }
        }
        s.supported_modes = modes.into_iter().take(12).collect();
    }

    // 8. GPU & Vulkan
    if let Some(gpu) = sections.get("GPU") {
        for line in gpu.lines() {
            let trimmed = line.trim();
            if let Some(rest) = trimmed.strip_prefix("GLES:") {
                let parts: Vec<&str> = rest.split(',').map(|x| x.trim()).collect();
                if let Some(v) = parts.first() {
                    s.gpu_vendor = v.to_string();
                }
                if let Some(r) = parts.get(1) {
                    s.gpu_renderer = r.to_string();
                }
                if let Some(g) = parts.get(2) {
                    s.gles_version = g.to_string();
                }
                break;
            }
        }
    }
    s.vulkan_supported = sections
        .get("VULKAN")
        .map(|v| v.trim().eq_ignore_ascii_case("true"))
        .unwrap_or(false);

    // 9. DRM & Audio Bitstream & Codecs
    if let Some(drm) = sections.get("DRM") {
        let low = drm.to_lowercase();
        s.widevine_level = if low.contains("l1") {
            "L1 (4K HDCP Certified)".to_string()
        } else if low.contains("l3") {
            "L3 (SD Software)".to_string()
        } else {
            "Unknown".to_string()
        };
    }
    if let Some(audio) = sections.get("AUDIO") {
        let upper = audio.to_uppercase();
        let mut fmts = BTreeSet::new();
        for (cue, label) in [
            ("TRUEHD", "Dolby TrueHD"),
            ("E_AC3_JOC", "Dolby Atmos (DD+ JOC)"),
            ("EAC3_JOC", "Dolby Atmos (DD+ JOC)"),
            ("E_AC3", "Dolby Digital+ (EAC3)"),
            ("EAC3", "Dolby Digital+ (EAC3)"),
            ("AC3", "Dolby Digital (AC3)"),
            ("DTS_HD", "DTS-HD Master Audio"),
            ("DTS_UHD", "DTS:X"),
            ("DTS", "DTS 5.1"),
            ("PCM_16", "LPCM 16-bit"),
            ("PCM_24", "LPCM 24-bit"),
            ("IEC61937", "HDMI Bitstream Passthrough"),
        ] {
            if upper.contains(cue) {
                fmts.insert(label.to_string());
            }
        }
        s.audio_bitstream_formats = fmts.into_iter().collect();
    }
    if let Some(codecs) = sections.get("CODECS") {
        let mut hw = BTreeSet::new();
        for line in codecs.lines() {
            let t = line.trim();
            if t.contains("c2.") || t.contains("OMX.") {
                if let Some(tok) = t.split_whitespace().find(|x| x.contains("c2.") || x.contains("OMX.")) {
                    let clean = tok.trim_matches(|c: char| !c.is_ascii_alphanumeric() && c != '.' && c != '-' && c != '_');
                    if !clean.is_empty() && !clean.contains("google") {
                        hw.insert(clean.to_string());
                    }
                }
            }
        }
        s.hardware_video_decoders = hw.into_iter().take(24).collect();
    }

    // 10. Network
    if let Some(net) = sections.get("NET") {
        let mut dns = BTreeSet::new();
        for line in net.lines() {
            let t = line.trim();
            if t.contains("wlan0") && s.network_interface.is_empty() {
                s.network_interface = "Wi-Fi (wlan0)".to_string();
            } else if t.contains("eth0") && s.network_interface.is_empty() {
                s.network_interface = "Ethernet (eth0)".to_string();
            }
            if let Some(rest) = t.strip_prefix("link/ether ") {
                if let Some(mac) = rest.split_whitespace().next() {
                    if s.mac_address.is_empty() {
                        s.mac_address = mac.to_uppercase();
                    }
                }
            }
            if t.contains("SSID:") {
                if let Some(after) = t.split("SSID:").nth(1) {
                    let ssid = after
                        .split(',')
                        .next()
                        .unwrap_or("")
                        .trim()
                        .trim_matches('"');
                    if !ssid.is_empty() && ssid != "<unknown ssid>" {
                        s.wifi_ssid = ssid.to_string();
                    }
                }
            }
            if let Some(rssi_s) = extract_kv_str(t, "RSSI:") {
                if let Ok(r) = rssi_s.trim().parse::<i32>() {
                    s.wifi_rssi_dbm = Some(r);
                }
            }
            if t.contains("Link speed:") {
                if let Some(after) = t.split("Link speed:").nth(1) {
                    if let Some(num) = after.trim().split(|c: char| !c.is_ascii_digit()).next() {
                        if let Ok(spd) = num.parse::<u32>() {
                            s.wifi_link_mbps = Some(spd);
                        }
                    }
                }
            }
            if t.contains("Frequency:") {
                if let Some(after) = t.split("Frequency:").nth(1) {
                    if let Some(num) = after.trim().split(|c: char| !c.is_ascii_digit()).next() {
                        if let Ok(f) = num.parse::<u32>() {
                            s.wifi_freq_mhz = Some(f);
                        }
                    }
                }
            }
            if t.parse::<std::net::Ipv4Addr>().is_ok() {
                dns.insert(t.to_string());
            }
        }
        s.dns_servers = dns.into_iter().collect();
    }

    // 11. Battery / Power
    if let Some(bat) = sections.get("BATTERY") {
        if bat.contains("AC powered: true") {
            s.power_source = "AC Mains Adapter".to_string();
        } else if bat.contains("USB powered: true") {
            s.power_source = "USB Power".to_string();
        } else {
            s.power_source = "Battery".to_string();
        }
        for line in bat.lines() {
            if let Some(rest) = line.trim().strip_prefix("level:") {
                if let Ok(lvl) = rest.trim().parse::<u32>() {
                    s.battery_level = Some(lvl);
                }
            }
        }
    }

    // 12. Installed 3rd-party / Media Apps
    if let Some(apps_raw) = sections.get("APPS") {
        for line in apps_raw.lines() {
            if let Some(rest) = line.trim().strip_prefix("package:") {
                if let Some((apk_path, pkg)) = rest.rsplit_once('=') {
                    let pkg_name = pkg.trim().to_string();
                    s.installed_apps.push(InstalledApp {
                        label: prettify_package_label(&pkg_name),
                        package_name: pkg_name,
                        version_name: String::new(),
                        version_code: 0,
                        is_system: false,
                        apk_path: apk_path.trim().to_string(),
                    });
                }
            }
        }
        s.installed_apps.sort_by(|a, b| a.label.cmp(&b.label));
    }

    s
}

/// Optional deep enrichment for installed app versions (takes ~300ms when viewing Apps tab).
pub async fn enrich_app_versions(adb_bin: &str, target: &str, apps: &mut [InstalledApp]) {
    let raw = run_adb(
        adb_bin,
        &[
            "-s",
            target,
            "shell",
            "dumpsys package packages | grep -E 'Package \\[|versionCode=|versionName='",
        ],
        8,
    )
    .await
    .unwrap_or_default();

    let mut map: HashMap<String, (String, u64)> = HashMap::new();
    let mut cur_pkg = String::new();
    let mut cur_vcode = 0u64;
    let mut cur_vname = String::new();

    for line in raw.lines() {
        let t = line.trim();
        if let Some(rest) = t.strip_prefix("Package [") {
            if !cur_pkg.is_empty() {
                map.insert(cur_pkg.clone(), (cur_vname.clone(), cur_vcode));
            }
            cur_pkg = rest.split(']').next().unwrap_or("").to_string();
            cur_vcode = 0;
            cur_vname.clear();
        } else if t.contains("versionCode=") {
            if let Some(vc) = t.split("versionCode=").nth(1).and_then(|s| s.split_whitespace().next()) {
                cur_vcode = vc.parse().unwrap_or(0);
            }
        } else if let Some(vn) = t.strip_prefix("versionName=") {
            cur_vname = vn.trim().to_string();
        }
    }
    if !cur_pkg.is_empty() {
        map.insert(cur_pkg, (cur_vname, cur_vcode));
    }

    for app in apps.iter_mut() {
        if let Some((vn, vc)) = map.get(&app.package_name) {
            app.version_name = vn.clone();
            app.version_code = *vc;
        }
    }
}

fn prettify_package_label(pkg: &str) -> String {
    match pkg {
        "com.vaultindex.tv" => "VaultIndex TV".to_string(),
        "com.vaultindex.mobile" => "VaultIndex Mobile".to_string(),
        "com.stremio.one" => "Stremio".to_string(),
        "org.videolan.vlc" => "VLC for Android".to_string(),
        "org.xbmc.kodi" => "Kodi".to_string(),
        "is.xyz.mpv" => "mpv-android".to_string(),
        "com.teamsmart.videomanager.tv" | "app.liskovsoft.smarttubetv" => "SmartTube".to_string(),
        "com.retroarch" | "com.retroarch.aarch64" => "RetroArch".to_string(),
        _ => {
            let low = pkg.to_lowercase();
            if low.contains("nuvio") {
                "Nuvio".to_string()
            } else if low.contains("bitchord") {
                "BitChord".to_string()
            } else if low.contains("vyse") {
                "VyseTV".to_string()
            } else {
                let tail = pkg.rsplit('.').next().unwrap_or(pkg);
                let mut chars = tail.chars();
                match chars.next() {
                    Some(c) => c.to_uppercase().collect::<String>() + chars.as_str(),
                    None => pkg.to_string(),
                }
            }
        }
    }
}

fn first_non_empty(opts: &[&str]) -> String {
    for &o in opts {
        if !o.is_empty() {
            return o.to_string();
        }
    }
    String::new()
}

fn round2(v: f64) -> f64 {
    (v * 100.0).round() / 100.0
}

fn extract_kv_num(line: &str, key: &str) -> Option<u32> {
    extract_kv_str(line, key)?.trim().parse::<u32>().ok()
}

fn extract_kv_str(line: &str, key: &str) -> Option<String> {
    let idx = line.find(key)?;
    let rest = &line[idx + key.len()..];
    let val = rest
        .split(|c: char| c == ',' || c == ' ' || c == '}')
        .next()
        .unwrap_or("")
        .trim();
    if val.is_empty() {
        None
    } else {
        Some(val.to_string())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_batched_hardware_and_software_probe() {
        let raw = "\
===PROPS===
[ro.build.version.release]: [12]
[ro.build.version.sdk]: [31]
[ro.build.version.security_patch]: [2024-05-05]
[ro.product.device]: [sabrina]
[ro.board.platform]: [g12a]
[ro.product.cpu.abilist]: [armeabi-v7a,armeabi]
===UNAME===
Linux localhost 4.9.269 #1 SMP PREEMPT
===SELINUX===
Enforcing
===UPTIME===
90061.45 12345.00
===CPUINFO===
processor\t: 0
processor\t: 1
processor\t: 2
processor\t: 3
Features\t: half thumb fastmult vfp edsp neon vfpv3 tls vfpv4
Hardware\t: Amlogic
===CPUFREQ===
100000,1908000,1200000
===MEMINFO===
MemTotal:        1953792 kB
MemAvailable:     819200 kB
SwapTotal:        524288 kB
===DF===
Filesystem 1K-blocks Used Available Use% Mounted on
/dev/block/dm-5 5242880 2097152 3145728 40% /data
===WM===
Physical size: 1920x1080
Override size: 3840x2160
Physical density: 320
===APPS===
package:/data/app/com.vaultindex.tv/base.apk=com.vaultindex.tv
package:/data/app/com.stremio.one/base.apk=com.stremio.one
===THERMAL===
soc_thermal=42000
";
        let specs = parse_batch_probe(raw);
        assert_eq!(specs.android_version, "12");
        assert_eq!(specs.sdk_int, 31);
        assert_eq!(specs.selinux, "Enforcing");
        assert_eq!(specs.uptime_label, "1d 1h 1m");
        assert_eq!(specs.cpu_cores, 4);
        assert_eq!(specs.cpu_model, "Amlogic");
        assert_eq!(specs.cpu_max_mhz, 1908);
        assert_eq!(specs.ram_total_mb, 1908);
        assert_eq!(specs.ram_available_mb, 800);
        assert_eq!(specs.zram_swap_total_mb, 512);
        assert!((specs.storage_internal_total_gb - 5.0).abs() < 0.05);
        assert_eq!(specs.display_width, 3840);
        assert_eq!(specs.display_height, 2160);
        assert_eq!(specs.display_density_dpi, 320);
        assert_eq!(specs.installed_apps.len(), 2);
        assert_eq!(specs.installed_apps[0].label, "Stremio");
        assert_eq!(specs.installed_apps[1].label, "VaultIndex TV");
        assert_eq!(specs.thermals[0].zone, "soc_thermal");
        assert_eq!(specs.thermals[0].temp_c, 42.0);
    }
}
