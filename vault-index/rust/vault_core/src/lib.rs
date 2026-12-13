pub mod archive;
pub mod models;
pub mod proxy;
pub mod state_index;

use jni::objects::{JClass, JLongArray, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

fn get_str(env: &mut JNIEnv, s: &JString) -> String {
    if s.is_null() {
        return String::new();
    }
    env.get_string(s)
        .map(|js| js.into())
        .unwrap_or_default()
}

fn ret_str(env: &mut JNIEnv, val: &str) -> jstring {
    env.new_string(val)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeInitState(
    mut env: JNIEnv,
    _class: JClass,
    state_path: JString,
    curated_json: JString,
    seed_version: jint,
) -> jstring {
    let sp = get_str(&mut env, &state_path);
    let cj = get_str(&mut env, &curated_json);
    match state_index::load_and_seed_state(&sp, &cj, seed_version) {
        Ok(json) => ret_str(&mut env, &json),
        Err(_) => ret_str(&mut env, ""),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeSaveState(
    mut env: JNIEnv,
    _class: JClass,
    state_path: JString,
    state_json: JString,
) -> jboolean {
    let sp = get_str(&mut env, &state_path);
    let sj = get_str(&mut env, &state_json);
    if state_index::save_state_json(&sp, &sj).is_ok() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeFolderCountsJson(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let out = state_index::folder_subtree_counts_json();
    ret_str(&mut env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeSearchFoldersJson(
    mut env: JNIEnv,
    _class: JClass,
    root_folder_id: JString,
    query: JString,
    type_filter: JString,
    source_filter: JString,
    audio_filter: JString,
) -> jstring {
    let rf = get_str(&mut env, &root_folder_id);
    let q = get_str(&mut env, &query);
    let tf = get_str(&mut env, &type_filter);
    let sf = get_str(&mut env, &source_filter);
    let af = get_str(&mut env, &audio_filter);
    let root_opt = if rf.trim().is_empty() { None } else { Some(rf.as_str()) };
    let out = state_index::search_folders_json(root_opt, &q, &tf, &sf, &af);
    ret_str(&mut env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeParseSearchDocsJson(
    mut env: JNIEnv,
    _class: JClass,
    raw_json: JString,
    query: JString,
) -> jstring {
    let raw = get_str(&mut env, &raw_json);
    let q = get_str(&mut env, &query);
    let out = archive::parse_and_score_search_json(&raw, &q);
    ret_str(&mut env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeParseMetadataFilesJson(
    mut env: JNIEnv,
    _class: JClass,
    raw_json: JString,
    identifier: JString,
) -> jstring {
    let raw = get_str(&mut env, &raw_json);
    let id = get_str(&mut env, &identifier);
    match archive::parse_metadata_files_json(&raw, &id) {
        Ok(out) => ret_str(&mut env, &out),
        Err(err) => {
            let msg = format!("__ERR__:{}", err);
            ret_str(&mut env, &msg)
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeParseM3uJson(
    mut env: JNIEnv,
    _class: JClass,
    raw_text: JString,
) -> jstring {
    let txt = get_str(&mut env, &raw_text);
    let out = archive::parse_m3u_json(&txt);
    ret_str(&mut env, &out)
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeStartProxy(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    proxy::ensure_started() as jint
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativePrewarmProxy(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
) {
    let u = get_str(&mut env, &url);
    proxy::prewarm(&u);
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativePublishPlaylist(
    mut env: JNIEnv,
    _class: JClass,
    slug: JString,
    m3u8: JString,
) {
    let s = get_str(&mut env, &slug);
    let m = get_str(&mut env, &m3u8);
    proxy::publish_playlist(&s, &m);
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeClearProxyCache(
    _env: JNIEnv,
    _class: JClass,
) {
    proxy::clear_cache();
}

#[no_mangle]
pub extern "system" fn Java_com_vaultindex_tv_data_RustVaultCore_nativeProxyStats<'a>(
    env: JNIEnv<'a>,
    _class: JClass<'a>,
) -> JLongArray<'a> {
    let (hits, bytes) = proxy::stats();
    let arr = env.new_long_array(2).unwrap();
    let vals: [jlong; 2] = [hits as jlong, bytes as jlong];
    let _ = env.set_long_array_region(&arr, 0, &vals);
    arr
}
