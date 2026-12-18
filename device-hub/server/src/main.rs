mod adb;
mod apks;
mod inspector;
mod models;

use adb::{
    detect_lan_subnets, find_adb_binary, load_registry, now_ms, run_adb, run_adb_bytes,
    save_registry, scan_and_reconcile,
};
use apks::{
    download_apk_from_public_url, find_aapt2_binary, install_apk_to_target, scan_apk_library,
};
use axum::{
    extract::{DefaultBodyLimit, Multipart, Path, State},
    http::{header, StatusCode},
    response::{
        sse::{Event, KeepAlive, Sse},
        Html, IntoResponse, Json, Response,
    },
    routing::{get, post},
    Router,
};
use models::{ApkPackageEntry, DeviceRecord, DeviceStatus, HubEvent, InstallResult};
use serde::{Deserialize, Serialize};
use std::{
    collections::HashMap,
    convert::Infallible,
    net::SocketAddr,
    path::PathBuf,
    sync::Arc,
    time::Duration,
};
use tokio::sync::{broadcast, Mutex, RwLock};
use tokio_stream::{wrappers::BroadcastStream, StreamExt};

const EMBEDDED_WEB_HTML: &str = include_str!("../../web/index.html");

struct AppState {
    repo_root: PathBuf,
    registry_path: PathBuf,
    apk_upload_dir: PathBuf,
    adb_bin: String,
    aapt2_bin: Option<String>,
    devices: RwLock<Vec<DeviceRecord>>,
    apk_cache: Mutex<HashMap<String, ApkPackageEntry>>,
    scan_lock: Mutex<()>,
    events_tx: broadcast::Sender<HubEvent>,
}

impl AppState {
    fn emit(&self, ev: HubEvent) {
        let _ = self.events_tx.send(ev);
    }

    async fn persist_devices(&self) {
        let snapshot = self.devices.read().await.clone();
        let path = self.registry_path.clone();
        tokio::task::spawn_blocking(move || save_registry(&path, &snapshot)).await.ok();
    }
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct BootstrapPayload {
    devices: Vec<DeviceRecord>,
    apks: Vec<ApkPackageEntry>,
    lan_ips: Vec<String>,
    port: u16,
    adb_found: bool,
    aapt2_found: bool,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct ConnectPayload {
    host: String,
    port: Option<u16>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct AliasPayload {
    alias: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct KeyEventPayload {
    keycode: i32,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct PackageActionPayload {
    package_name: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct BatchInstallPayload {
    apk_id: String,
    device_ids: Vec<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct FetchApkUrlPayload {
    url: String,
    name: Option<String>,
}

fn find_repo_root() -> PathBuf {
    if let Ok(p) = std::env::var("VAULTHUB_ROOT") {
        let pb = PathBuf::from(p);
        if pb.exists() {
            return pb;
        }
    }
    let mut cur = std::env::current_dir().unwrap_or_else(|_| PathBuf::from("."));
    for _ in 0..5 {
        if cur.join("device-hub").exists() {
            return cur;
        }
        if !cur.pop() {
            break;
        }
    }
    std::env::current_dir().unwrap_or_else(|_| PathBuf::from("."))
}

#[tokio::main]
async fn main() {
    let repo_root = find_repo_root();
    let hub_dir = repo_root.join("device-hub");
    let data_dir = hub_dir.join("data");
    let apk_upload_dir = hub_dir.join("apks");
    let _ = std::fs::create_dir_all(&data_dir);
    let _ = std::fs::create_dir_all(&apk_upload_dir);

    let registry_path = data_dir.join("devices.json");
    let initial_devices = load_registry(&registry_path);
    let adb_bin = find_adb_binary();
    let aapt2_bin = find_aapt2_binary();
    let (events_tx, _) = broadcast::channel::<HubEvent>(128);

    let port: u16 = std::env::var("PORT")
        .ok()
        .and_then(|s| s.parse().ok())
        .unwrap_or(8790);
    let bind_host = std::env::var("HOST").unwrap_or_else(|_| "0.0.0.0".to_string());

    let state = Arc::new(AppState {
        repo_root,
        registry_path,
        apk_upload_dir,
        adb_bin,
        aapt2_bin,
        devices: RwLock::new(initial_devices),
        apk_cache: Mutex::new(HashMap::new()),
        scan_lock: Mutex::new(()),
        events_tx,
    });

    // Trigger an initial background scan immediately on startup so cached devices refresh seamlessly
    {
        let st = Arc::clone(&state);
        tokio::spawn(async move {
            perform_full_scan(st).await;
        });
    }

    let app = Router::new()
        .route("/", get(serve_index))
        .route("/api/bootstrap", get(api_bootstrap))
        .route("/api/events", get(api_events))
        .route("/api/scan", post(api_scan))
        .route("/api/connect", post(api_connect))
        .route("/api/devices", get(api_devices))
        .route("/api/devices/:id/inspect", post(api_inspect_device))
        .route("/api/devices/:id/alias", post(api_rename_device))
        .route("/api/devices/:id/forget", post(api_forget_device))
        .route("/api/devices/:id/screenshot", get(api_device_screenshot))
        .route("/api/devices/:id/keyevent", post(api_device_keyevent))
        .route("/api/devices/:id/app/launch", post(api_launch_app))
        .route("/api/devices/:id/app/uninstall", post(api_uninstall_app))
        .route("/api/devices/:id/reboot", post(api_reboot_device))
        .route("/api/apks", get(api_list_apks))
        .route("/api/apks/upload", post(api_upload_apk))
        .route("/api/apks/fetch-url", post(api_fetch_apk_url))
        .route("/api/install", post(api_batch_install))
        .layer(DefaultBodyLimit::max(512 * 1024 * 1024)) // Allow up to 512MB APK uploads
        .with_state(state);

    let addr: SocketAddr = format!("{bind_host}:{port}")
        .parse()
        .expect("Valid bind address");
    let (lan_ips, _) = detect_lan_subnets().await;
    println!("VaultHub Device Studio listening on http://{bind_host}:{port}");
    for ip in &lan_ips {
        println!("  LAN URL: http://{ip}:{port}");
    }

    let listener = tokio::net::TcpListener::bind(addr)
        .await
        .expect("Failed binding port");
    axum::serve(listener, app).await.expect("Server error");
}

async fn serve_index() -> impl IntoResponse {
    // Read disk file during dev if available so web edits don't even require recompile; fall back to embedded HTML
    if let Ok(root) = std::env::var("VAULTHUB_ROOT") {
        let p = PathBuf::from(root).join("device-hub/web/index.html");
        if let Ok(s) = std::fs::read_to_string(p) {
            return Html(s);
        }
    }
    let dev_path = find_repo_root().join("device-hub/web/index.html");
    if let Ok(s) = std::fs::read_to_string(dev_path) {
        return Html(s);
    }
    Html(EMBEDDED_WEB_HTML.to_string())
}

async fn api_bootstrap(State(st): State<Arc<AppState>>) -> Json<BootstrapPayload> {
    let devices = st.devices.read().await.clone();
    let mut cache = st.apk_cache.lock().await;
    let apks = scan_apk_library(&st.repo_root, st.aapt2_bin.as_deref(), &mut cache).await;
    let (lan_ips, _) = detect_lan_subnets().await;
    let port: u16 = std::env::var("PORT")
        .ok()
        .and_then(|s| s.parse().ok())
        .unwrap_or(8790);

    Json(BootstrapPayload {
        devices,
        apks,
        lan_ips,
        port,
        adb_found: PathBuf::from(&st.adb_bin).exists() || st.adb_bin == "adb",
        aapt2_found: st.aapt2_bin.is_some(),
    })
}

async fn api_events(
    State(st): State<Arc<AppState>>,
) -> Sse<impl tokio_stream::Stream<Item = Result<Event, Infallible>>> {
    let rx = st.events_tx.subscribe();
    let stream = BroadcastStream::new(rx).filter_map(|res| match res {
        Ok(ev) => {
            let json = serde_json::to_string(&ev).unwrap_or_else(|_| "{}".to_string());
            Some(Ok(Event::default().data(json)))
        }
        Err(_) => None,
    });
    Sse::new(stream).keep_alive(
        KeepAlive::new()
            .interval(Duration::from_secs(12))
            .text("ping"),
    )
}

async fn api_devices(State(st): State<Arc<AppState>>) -> Json<Vec<DeviceRecord>> {
    Json(st.devices.read().await.clone())
}

async fn perform_full_scan(st: Arc<AppState>) -> Vec<DeviceRecord> {
    let _guard = st.scan_lock.lock().await;
    let (_, prefixes) = detect_lan_subnets().await;
    st.emit(HubEvent::ScanStarted { subnets: prefixes });

    let existing = st.devices.read().await.clone();
    let tx_clone = st.events_tx.clone();
    let (updated, elapsed_ms) = scan_and_reconcile(&st.adb_bin, existing, move |stage, found| {
        let _ = tx_clone.send(HubEvent::ScanProgress {
            stage,
            found_ports: found,
        });
    })
    .await;

    let online_count = updated
        .iter()
        .filter(|d| d.status == DeviceStatus::Online)
        .count();
    let total_known = updated.len();

    *st.devices.write().await = updated.clone();
    st.persist_devices().await;
    st.emit(HubEvent::ScanCompleted {
        duration_ms: elapsed_ms,
        online_count,
        total_known,
    });
    st.emit(HubEvent::DevicesUpdated);

    // Kick off deep inspection concurrently for any online device with stale (>5 min) or missing specs
    let now = now_ms();
    for dev in updated.iter().filter(|d| {
        d.status == DeviceStatus::Online
            && (d.specs.is_none() || now.saturating_sub(d.last_inspected_ms) > 300_000)
    }) {
        let st_c = Arc::clone(&st);
        let id = dev.id.clone();
        let target = dev.adb_target.clone();
        tokio::spawn(async move {
            let _ = inspect_and_store_device(st_c, id, target, false).await;
        });
    }

    updated
}

async fn api_scan(State(st): State<Arc<AppState>>) -> Json<Vec<DeviceRecord>> {
    let updated = perform_full_scan(st).await;
    Json(updated)
}

async fn api_connect(
    State(st): State<Arc<AppState>>,
    Json(payload): Json<ConnectPayload>,
) -> Response {
    let host = payload.host.trim();
    if host.is_empty() {
        return (StatusCode::BAD_REQUEST, Json(serde_json::json!({"error": "Host required"}))).into_response();
    }
    let port = payload.port.unwrap_or(5555);
    let ep = if host.contains(':') {
        host.to_string()
    } else {
        format!("{host}:{port}")
    };
    let res = run_adb(&st.adb_bin, &["connect", &ep], 5).await;
    match res {
        Ok(msg) => {
            let devices = perform_full_scan(st).await;
            Json(serde_json::json!({ "message": msg.trim(), "devices": devices })).into_response()
        }
        Err(err) => (StatusCode::BAD_GATEWAY, Json(serde_json::json!({ "error": err }))).into_response(),
    }
}

async fn inspect_and_store_device(
    st: Arc<AppState>,
    device_id: String,
    target: String,
    enrich_versions: bool,
) -> Result<DeviceRecord, String> {
    let mut specs = inspector::inspect_device(&st.adb_bin, &target).await?;
    if enrich_versions && !specs.installed_apps.is_empty() {
        inspector::enrich_app_versions(&st.adb_bin, &target, &mut specs.installed_apps).await;
    }
    let now = now_ms();
    let mut guard = st.devices.write().await;
    let Some(dev) = guard.iter_mut().find(|d| d.id == device_id) else {
        return Err("Device not found".to_string());
    };
    dev.last_inspected_ms = now;
    dev.last_seen_ms = now;
    dev.status = DeviceStatus::Online;
    dev.specs = Some(specs);
    let out = dev.clone();
    drop(guard);

    st.persist_devices().await;
    st.emit(HubEvent::DeviceInspected {
        device_id: out.id.clone(),
    });
    st.emit(HubEvent::DevicesUpdated);
    Ok(out)
}

async fn api_inspect_device(
    State(st): State<Arc<AppState>>,
    Path(id): Path<String>,
) -> Response {
    let target = {
        let guard = st.devices.read().await;
        match guard.iter().find(|d| d.id == id) {
            Some(d) if d.status == DeviceStatus::Online => d.adb_target.clone(),
            Some(_) => {
                return (
                    StatusCode::CONFLICT,
                    Json(serde_json::json!({"error": "Device is offline/asleep"})),
                )
                    .into_response()
            }
            None => {
                return (
                    StatusCode::NOT_FOUND,
                    Json(serde_json::json!({"error": "Device not found"})),
                )
                    .into_response()
            }
        }
    };

    match inspect_and_store_device(st, id, target, true).await {
        Ok(dev) => Json(dev).into_response(),
        Err(err) => (StatusCode::BAD_GATEWAY, Json(serde_json::json!({"error": err}))).into_response(),
    }
}

async fn api_rename_device(
    State(st): State<Arc<AppState>>,
    Path(id): Path<String>,
    Json(payload): Json<AliasPayload>,
) -> Response {
    let clean = payload.alias.trim();
    let updated = {
        let mut guard = st.devices.write().await;
        let Some(dev) = guard.iter_mut().find(|d| d.id == id) else {
            return StatusCode::NOT_FOUND.into_response();
        };
        dev.custom_alias = if clean.is_empty() {
            None
        } else {
            Some(clean.to_string())
        };
        dev.clone()
    };
    st.persist_devices().await;
    st.emit(HubEvent::DevicesUpdated);
    Json(updated).into_response()
}

async fn api_forget_device(State(st): State<Arc<AppState>>, Path(id): Path<String>) -> Response {
    {
        let mut guard = st.devices.write().await;
        guard.retain(|d| d.id != id);
    }
    st.persist_devices().await;
    st.emit(HubEvent::DevicesUpdated);
    Json(serde_json::json!({"ok": true})).into_response()
}

async fn find_online_target(st: &AppState, id: &str) -> Result<String, Response> {
    let guard = st.devices.read().await;
    match guard.iter().find(|d| d.id == id) {
        Some(d) if d.status == DeviceStatus::Online => Ok(d.adb_target.clone()),
        Some(_) => Err((
            StatusCode::CONFLICT,
            Json(serde_json::json!({"error": "Device is offline"})),
        )
            .into_response()),
        None => Err((
            StatusCode::NOT_FOUND,
            Json(serde_json::json!({"error": "Device not found"})),
        )
            .into_response()),
    }
}

async fn api_device_screenshot(
    State(st): State<Arc<AppState>>,
    Path(id): Path<String>,
) -> Response {
    let target = match find_online_target(&st, &id).await {
        Ok(t) => t,
        Err(resp) => return resp,
    };
    match run_adb_bytes(&st.adb_bin, &["-s", &target, "exec-out", "screencap", "-p"], 12).await {
        Ok(bytes) => ([(header::CONTENT_TYPE, "image/png")], bytes).into_response(),
        Err(err) => (StatusCode::BAD_GATEWAY, Json(serde_json::json!({"error": err}))).into_response(),
    }
}

async fn api_device_keyevent(
    State(st): State<Arc<AppState>>,
    Path(id): Path<String>,
    Json(payload): Json<KeyEventPayload>,
) -> Response {
    let target = match find_online_target(&st, &id).await {
        Ok(t) => t,
        Err(resp) => return resp,
    };
    let kc = payload.keycode.to_string();
    match run_adb(&st.adb_bin, &["-s", &target, "shell", "input", "keyevent", &kc], 5).await {
        Ok(_) => Json(serde_json::json!({"ok": true})).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(serde_json::json!({"error": e}))).into_response(),
    }
}

async fn api_launch_app(
    State(st): State<Arc<AppState>>,
    Path(id): Path<String>,
    Json(payload): Json<PackageActionPayload>,
) -> Response {
    let target = match find_online_target(&st, &id).await {
        Ok(t) => t,
        Err(resp) => return resp,
    };
    let pkg = payload.package_name.trim();
    if !pkg.chars().all(|c| c.is_ascii_alphanumeric() || matches!(c, '.' | '_')) || pkg.is_empty() {
        return (StatusCode::BAD_REQUEST, Json(serde_json::json!({"error": "Invalid package"}))).into_response();
    }
    let res = run_adb(
        &st.adb_bin,
        &[
            "-s",
            &target,
            "shell",
            "monkey",
            "-p",
            pkg,
            "-c",
            "android.intent.category.LEANBACK_LAUNCHER",
            "1",
        ],
        6,
    )
    .await;
    if res.as_ref().map(|o| o.contains("No activities found")).unwrap_or(true) {
        let fallback = run_adb(
            &st.adb_bin,
            &[
                "-s",
                &target,
                "shell",
                "monkey",
                "-p",
                pkg,
                "-c",
                "android.intent.category.LAUNCHER",
                "1",
            ],
            6,
        )
        .await;
        return match fallback {
            Ok(msg) => Json(serde_json::json!({"ok": true, "message": msg.trim()})).into_response(),
            Err(e) => (StatusCode::BAD_GATEWAY, Json(serde_json::json!({"error": e}))).into_response(),
        };
    }
    Json(serde_json::json!({"ok": true})).into_response()
}

async fn api_uninstall_app(
    State(st): State<Arc<AppState>>,
    Path(id): Path<String>,
    Json(payload): Json<PackageActionPayload>,
) -> Response {
    let target = match find_online_target(&st, &id).await {
        Ok(t) => t,
        Err(resp) => return resp,
    };
    let pkg = payload.package_name.trim();
    if !pkg.chars().all(|c| c.is_ascii_alphanumeric() || matches!(c, '.' | '_')) || pkg.is_empty() {
        return (StatusCode::BAD_REQUEST, Json(serde_json::json!({"error": "Invalid package"}))).into_response();
    }
    match run_adb(&st.adb_bin, &["-s", &target, "uninstall", pkg], 30).await {
        Ok(msg) => {
            let _ = inspect_and_store_device(st, id, target, true).await;
            Json(serde_json::json!({"ok": true, "message": msg.trim()})).into_response()
        }
        Err(e) => (StatusCode::BAD_GATEWAY, Json(serde_json::json!({"error": e}))).into_response(),
    }
}

async fn api_reboot_device(State(st): State<Arc<AppState>>, Path(id): Path<String>) -> Response {
    let target = match find_online_target(&st, &id).await {
        Ok(t) => t,
        Err(resp) => return resp,
    };
    match run_adb(&st.adb_bin, &["-s", &target, "reboot"], 8).await {
        Ok(_) => Json(serde_json::json!({"ok": true})).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(serde_json::json!({"error": e}))).into_response(),
    }
}

async fn api_list_apks(State(st): State<Arc<AppState>>) -> Json<Vec<ApkPackageEntry>> {
    let mut cache = st.apk_cache.lock().await;
    Json(scan_apk_library(&st.repo_root, st.aapt2_bin.as_deref(), &mut cache).await)
}

async fn api_upload_apk(State(st): State<Arc<AppState>>, mut multipart: Multipart) -> Response {
    let mut saved: Vec<String> = Vec::new();
    while let Ok(Some(field)) = multipart.next_field().await {
        let fname = field.file_name().unwrap_or("uploaded.apk").to_string();
        if !fname.to_lowercase().ends_with(".apk") {
            continue;
        }
        let clean: String = fname
            .chars()
            .map(|c| if c.is_ascii_alphanumeric() || matches!(c, '.' | '-' | '_') { c } else { '_' })
            .collect();
        let Ok(bytes) = field.bytes().await else {
            return (StatusCode::BAD_REQUEST, Json(serde_json::json!({"error": "Failed reading upload"}))).into_response();
        };
        let dest = st.apk_upload_dir.join(&clean);
        if std::fs::write(&dest, &bytes).is_ok() {
            saved.push(clean);
        }
    }
    if saved.is_empty() {
        return (StatusCode::BAD_REQUEST, Json(serde_json::json!({"error": "No valid .apk file uploaded"}))).into_response();
    }
    let mut cache = st.apk_cache.lock().await;
    let apks = scan_apk_library(&st.repo_root, st.aapt2_bin.as_deref(), &mut cache).await;
    Json(serde_json::json!({ "saved": saved, "apks": apks })).into_response()
}

async fn api_fetch_apk_url(
    State(st): State<Arc<AppState>>,
    Json(payload): Json<FetchApkUrlPayload>,
) -> Response {
    let url = payload.url.clone();
    let dir = st.apk_upload_dir.clone();
    let name = payload.name.clone();
    let dl = tokio::task::spawn_blocking(move || download_apk_from_public_url(&url, &dir, name.as_deref())).await;
    match dl {
        Ok(Ok(path)) => {
            let mut cache = st.apk_cache.lock().await;
            let apks = scan_apk_library(&st.repo_root, st.aapt2_bin.as_deref(), &mut cache).await;
            Json(serde_json::json!({
                "saved": path.file_name().and_then(|s| s.to_str()).unwrap_or("app.apk"),
                "apks": apks
            }))
            .into_response()
        }
        Ok(Err(err)) => (StatusCode::BAD_REQUEST, Json(serde_json::json!({"error": err}))).into_response(),
        Err(_) => (StatusCode::INTERNAL_SERVER_ERROR, Json(serde_json::json!({"error": "Fetch task failed"}))).into_response(),
    }
}

async fn api_batch_install(
    State(st): State<Arc<AppState>>,
    Json(payload): Json<BatchInstallPayload>,
) -> Response {
    let apk = {
        let mut cache = st.apk_cache.lock().await;
        let list = scan_apk_library(&st.repo_root, st.aapt2_bin.as_deref(), &mut cache).await;
        match list.into_iter().find(|a| a.id == payload.apk_id) {
            Some(a) => a,
            None => {
                return (StatusCode::NOT_FOUND, Json(serde_json::json!({"error": "APK not found"}))).into_response();
            }
        }
    };

    let targets: Vec<(String, String, String)> = {
        let guard = st.devices.read().await;
        guard
            .iter()
            .filter(|d| payload.device_ids.contains(&d.id) && d.status == DeviceStatus::Online)
            .map(|d| (d.id.clone(), d.custom_alias.clone().unwrap_or_else(|| d.friendly_name.clone()), d.adb_target.clone()))
            .collect()
    };

    if targets.is_empty() {
        return (StatusCode::BAD_REQUEST, Json(serde_json::json!({"error": "No online target devices selected"}))).into_response();
    }

    let mut handles = Vec::with_capacity(targets.len());
    for (dev_id, dev_name, adb_target) in targets {
        let st_c = Arc::clone(&st);
        let apk_c = apk.clone();
        handles.push(tokio::spawn(async move {
            st_c.emit(HubEvent::InstallProgress {
                device_id: dev_id.clone(),
                device_name: dev_name.clone(),
                apk_name: apk_c.app_name.clone(),
                status: format!("Pushing {} to {}…", apk_c.file_name, dev_name),
                success: None,
            });

            let res = install_apk_to_target(&st_c.adb_bin, &adb_target, &apk_c.file_path).await;
            let (success, message) = match res {
                Ok(m) => (true, m),
                Err(e) => (false, e),
            };

            st_c.emit(HubEvent::InstallProgress {
                device_id: dev_id.clone(),
                device_name: dev_name.clone(),
                apk_name: apk_c.app_name.clone(),
                status: message.clone(),
                success: Some(success),
            });

            if success {
                let _ = inspect_and_store_device(Arc::clone(&st_c), dev_id.clone(), adb_target, true).await;
            }

            InstallResult {
                device_id: dev_id,
                device_name: dev_name,
                apk_id: apk_c.id,
                apk_name: apk_c.app_name,
                success,
                message,
            }
        }));
    }

    let mut results = Vec::new();
    for h in handles {
        if let Ok(r) = h.await {
            results.push(r);
        }
    }
    Json(serde_json::json!({ "results": results })).into_response()
}
