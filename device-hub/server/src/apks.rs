use crate::adb::run_adb;
use crate::models::ApkPackageEntry;
use std::collections::HashMap;
use std::net::{IpAddr, ToSocketAddrs};
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::time::UNIX_EPOCH;
use tokio::process::Command;

pub fn find_aapt2_binary() -> Option<String> {
    if let Ok(p) = std::env::var("AAPT2") {
        if Path::new(&p).exists() {
            return Some(p);
        }
    }
    let home = std::env::var("HOME").unwrap_or_default();
    let mut roots = vec![
        PathBuf::from("/opt/homebrew/share/android-commandlinetools/build-tools"),
        PathBuf::from("/usr/local/share/android-commandlinetools/build-tools"),
    ];
    if !home.is_empty() {
        roots.push(PathBuf::from(format!("{home}/Library/Android/sdk/build-tools")));
        roots.push(PathBuf::from(format!("{home}/Android/Sdk/build-tools")));
    }
    if cfg!(windows) {
        if let Ok(local) = std::env::var("LOCALAPPDATA") {
            roots.push(PathBuf::from(format!("{local}\\Android\\Sdk\\build-tools")));
        }
    }
    let exe_name = if cfg!(windows) { "aapt2.exe" } else { "aapt2" };
    for root in roots {
        if let Ok(entries) = std::fs::read_dir(&root) {
            let mut dirs: Vec<PathBuf> = entries.flatten().map(|e| e.path()).collect();
            dirs.sort();
            dirs.reverse(); // newest build-tools first
            for d in dirs {
                let candidate = d.join(exe_name);
                if candidate.exists() {
                    return Some(candidate.to_string_lossy().to_string());
                }
            }
        }
    }
    None
}

pub fn default_apk_dirs(repo_root: &Path) -> Vec<(String, PathBuf)> {
    let mut out = vec![
        ("APK Hub".to_string(), repo_root.join("device-hub").join("apks")),
        ("VaultIndex Releases".to_string(), repo_root.join("vault-index").join("releases")),
    ];
    if let Ok(home) = std::env::var("HOME").or_else(|_| std::env::var("USERPROFILE")) {
        out.push(("Downloads".to_string(), PathBuf::from(home).join("Downloads")));
    }
    out
}

pub async fn scan_apk_library(
    repo_root: &Path,
    aapt2: Option<&str>,
    cache: &mut HashMap<String, ApkPackageEntry>,
) -> Vec<ApkPackageEntry> {
    let dirs = default_apk_dirs(repo_root);
    let mut found_files: Vec<(String, PathBuf, u64, u64)> = Vec::new();

    for (label, dir) in dirs {
        let Ok(entries) = std::fs::read_dir(&dir) else {
            continue;
        };
        for entry in entries.flatten() {
            let path = entry.path();
            if !path.is_file() {
                continue;
            }
            let ext_ok = path
                .extension()
                .and_then(|e| e.to_str())
                .map(|e| e.eq_ignore_ascii_case("apk"))
                .unwrap_or(false);
            if !ext_ok {
                continue;
            }
            if let Ok(meta) = entry.metadata() {
                let size_bytes = meta.len();
                let modified_ms = meta
                    .modified()
                    .ok()
                    .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
                    .map(|d| d.as_millis() as u64)
                    .unwrap_or(0);
                found_files.push((label.clone(), path, size_bytes, modified_ms));
            }
        }
    }

    let mut out = Vec::with_capacity(found_files.len());
    for (source_dir, path, size_bytes, modified_ms) in found_files {
        let path_str = path.to_string_lossy().to_string();
        if let Some(cached) = cache.get(&path_str) {
            if cached.size_bytes == size_bytes && cached.modified_ms == modified_ms {
                out.push(cached.clone());
                continue;
            }
        }

        let file_name = path
            .file_name()
            .and_then(|n| n.to_str())
            .unwrap_or("app.apk")
            .to_string();

        let mut entry = ApkPackageEntry {
            id: stable_apk_id(&path_str),
            file_name: file_name.clone(),
            file_path: path_str.clone(),
            source_dir,
            size_bytes,
            modified_ms,
            app_name: clean_filename_title(&file_name),
            package_name: String::new(),
            version_name: String::new(),
            version_code: 0,
            abis: Vec::new(),
            is_tv_banner: file_name.to_lowercase().contains("tv"),
        };

        if let Some(bin) = aapt2 {
            if let Ok(badging) = dump_aapt2_badging(bin, &path).await {
                apply_badging(&mut entry, &badging);
            }
        }

        cache.insert(path_str, entry.clone());
        out.push(entry);
    }

    out.sort_by(|a, b| {
        b.modified_ms
            .cmp(&a.modified_ms)
            .then_with(|| a.app_name.cmp(&b.app_name))
    });
    out
}

async fn dump_aapt2_badging(bin: &str, apk: &Path) -> Result<String, String> {
    let output = Command::new(bin)
        .args(["dump", "badging"])
        .arg(apk)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .output()
        .await
        .map_err(|e| e.to_string())?;
    Ok(String::from_utf8_lossy(&output.stdout).to_string())
}

fn apply_badging(entry: &mut ApkPackageEntry, badging: &str) {
    for line in badging.lines() {
        let l = line.trim();
        if l.starts_with("package:") {
            if let Some(v) = extract_quoted_field(l, "name='") {
                entry.package_name = v;
            }
            if let Some(v) = extract_quoted_field(l, "versionCode='") {
                entry.version_code = v.parse().unwrap_or(0);
            }
            if let Some(v) = extract_quoted_field(l, "versionName='") {
                entry.version_name = v;
            }
        } else if l.starts_with("application-label:") {
            if let Some(v) = l.strip_prefix("application-label:") {
                let clean = v.trim().trim_matches('\'');
                if !clean.is_empty() {
                    entry.app_name = clean.to_string();
                }
            }
        } else if l.starts_with("native-code:") {
            let abis: Vec<String> = l
                .strip_prefix("native-code:")
                .unwrap_or("")
                .split('\'')
                .map(|s| s.trim())
                .filter(|s| !s.is_empty())
                .map(|s| s.to_string())
                .collect();
            if !abis.is_empty() {
                entry.abis = abis;
            }
        } else if l.contains("leanback") || l.contains("banner=") {
            entry.is_tv_banner = true;
        }
    }
}

fn extract_quoted_field(line: &str, prefix: &str) -> Option<String> {
    let idx = line.find(prefix)?;
    let rest = &line[idx + prefix.len()..];
    let end = rest.find('\'')?;
    Some(rest[..end].to_string())
}

fn stable_apk_id(path: &str) -> String {
    let mut hash: u64 = 14695981039346656037;
    for b in path.as_bytes() {
        hash ^= *b as u64;
        hash = hash.wrapping_mul(1099511628211);
    }
    format!("apk_{hash:016x}")
}

fn clean_filename_title(name: &str) -> String {
    let stem = name.strip_suffix(".apk").or_else(|| name.strip_suffix(".APK")).unwrap_or(name);
    stem.replace(['_', '+'], " ")
}

pub async fn install_apk_to_target(adb_bin: &str, target: &str, apk_path: &str) -> Result<String, String> {
    // `-r` replaces existing app keeping saved data; `-d` permits version downgrade if switching test builds
    let out = run_adb(adb_bin, &["-s", target, "install", "-r", "-d", apk_path], 180).await?;
    if out.contains("Success") {
        Ok("Installed / Updated cleanly (Success)".to_string())
    } else if out.to_lowercase().contains("failure") || out.to_lowercase().contains("error") {
        Err(out.trim().to_string())
    } else {
        Ok(out.trim().to_string())
    }
}

/// Validates a URL is strictly public HTTP(S) and does not target loopback, LAN, link-local, or cloud metadata IPs.
pub fn is_safe_public_apk_url(raw: &str) -> bool {
    let trimmed = raw.trim();
    let lower = trimmed.to_lowercase();
    if !(lower.starts_with("https://") || lower.starts_with("http://")) {
        return false;
    }
    let after_scheme = trimmed.split_once("://").map(|x| x.1).unwrap_or("");
    let authority = after_scheme.split('/').next().unwrap_or("");
    let host_port = authority.rsplit('@').next().unwrap_or("");
    let raw_host = if let Some(rest) = host_port.strip_prefix('[') {
        rest.split(']').next().unwrap_or("")
    } else {
        host_port.split(':').next().unwrap_or("")
    };
    let host = raw_host.trim().to_lowercase();

    if host.is_empty() || host == "localhost" || host.ends_with(".local") || host.ends_with(".internal") {
        return false;
    }

    let check_ip = |ip: IpAddr| -> bool {
        match ip {
            IpAddr::V4(v4) => {
                let o = v4.octets();
                if v4.is_loopback()
                    || v4.is_private()
                    || v4.is_link_local()
                    || v4.is_unspecified()
                    || v4.is_multicast()
                    || (o[0] == 100 && (64..=127).contains(&o[1]))
                {
                    return false;
                }
                true
            }
            IpAddr::V6(v6) => {
                let seg = v6.segments();
                !(v6.is_loopback()
                    || v6.is_unspecified()
                    || v6.is_multicast()
                    || (seg[0] & 0xfe00) == 0xfc00
                    || (seg[0] & 0xffc0) == 0xfe80)
            }
        }
    };

    if let Ok(ip) = host.parse::<IpAddr>() {
        return check_ip(ip);
    }

    if let Ok(addrs) = (host.as_str(), 443u16).to_socket_addrs() {
        let mut saw_any = false;
        for addr in addrs {
            saw_any = true;
            if !check_ip(addr.ip()) {
                return false;
            }
        }
        return saw_any;
    }
    false
}

pub fn download_apk_from_public_url(url: &str, dest_dir: &Path, custom_name: Option<&str>) -> Result<PathBuf, String> {
    if !is_safe_public_apk_url(url) {
        return Err("Only public HTTP/HTTPS APK URLs are allowed".to_string());
    }
    std::fs::create_dir_all(dest_dir).map_err(|e| format!("Failed creating APK dir: {e}"))?;

    let raw_name = custom_name
        .map(|s| s.to_string())
        .or_else(|| {
            url.split('?').next()?.rsplit('/').next().map(|s| s.to_string())
        })
        .unwrap_or_else(|| "downloaded-app.apk".to_string());

    let mut clean_name: String = raw_name
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() || matches!(c, '.' | '-' | '_') { c } else { '_' })
        .collect();
    if !clean_name.to_lowercase().ends_with(".apk") {
        clean_name.push_str(".apk");
    }

    let resp = ureq::get(url)
        .header("User-Agent", "VaultHub/1.0")
        .call()
        .map_err(|_| "Failed fetching remote APK URL".to_string())?;

    let mut reader = resp.into_body().into_reader();
    let target = dest_dir.join(&clean_name);
    let tmp = dest_dir.join(format!("{clean_name}.part"));
    let mut file = std::fs::File::create(&tmp).map_err(|e| format!("Failed writing file: {e}"))?;
    std::io::copy(&mut reader, &mut file).map_err(|_| {
        let _ = std::fs::remove_file(&tmp);
        "Download interrupted".to_string()
    })?;
    std::fs::rename(&tmp, &target).map_err(|e| format!("Failed saving APK: {e}"))?;
    Ok(target)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_aapt2_badging_fields() {
        let badging = "\
package: name='com.stremio.one' versionCode='100402' versionName='1.6.12'
application-label:'Stremio'
leanback-launcher
native-code: 'armeabi-v7a' 'arm64-v8a'
";
        let mut entry = ApkPackageEntry {
            id: "apk_1".into(),
            file_name: "Stremio.apk".into(),
            file_path: "/tmp/Stremio.apk".into(),
            source_dir: "APK Hub".into(),
            app_name: "Stremio".into(),
            package_name: String::new(),
            version_name: String::new(),
            version_code: 0,
            abis: vec![],
            size_bytes: 1024,
            modified_ms: 0,
            is_tv_banner: false,
        };
        apply_badging(&mut entry, badging);
        assert_eq!(entry.package_name, "com.stremio.one");
        assert_eq!(entry.version_code, 100402);
        assert_eq!(entry.version_name, "1.6.12");
        assert_eq!(entry.app_name, "Stremio");
        assert_eq!(entry.abis, vec!["armeabi-v7a", "arm64-v8a"]);
        assert!(entry.is_tv_banner);
    }

    #[test]
    fn ssrf_guard_blocks_loopback_private_and_metadata_urls() {
        assert!(!is_safe_public_apk_url("http://127.0.0.1:8080/app.apk"));
        assert!(!is_safe_public_apk_url("http://[::1]:8080/app.apk"));
        assert!(!is_safe_public_apk_url("http://localhost/app.apk"));
        assert!(!is_safe_public_apk_url("http://192.168.0.9/app.apk"));
        assert!(!is_safe_public_apk_url("http://169.254.169.254/latest/meta-data"));
        assert!(!is_safe_public_apk_url("file:///etc/passwd"));
        assert!(is_safe_public_apk_url("https://1.1.1.1/app.apk"));
        assert!(is_safe_public_apk_url("https://8.8.8.8/release.apk"));
    }
}
