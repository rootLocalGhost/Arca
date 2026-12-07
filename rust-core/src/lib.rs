pub mod engine;
pub mod progress;

use std::panic::{self, AssertUnwindSafe};

use jni::objects::{JByteArray, JClass, JObjectArray, JString};
use jni::sys::{jboolean, jint, jlong, JNI_TRUE};
use jni::JNIEnv;

use crate::engine::hasher::{analyze_directory, compute_hashes_from_fd, find_duplicates};
use crate::engine::sevenz_handler::modify_7z_entries;
use crate::engine::zip_handler::modify_zip_entries;
use crate::engine::{
    create_archive_from_paths, extract_archive_fd, list_archive_fd, read_entry_bytes_fd,
    test_archive_fd, ArchiveFormat, CompressionConfig,
};
use crate::progress::{
    cancel_operation, create_operation, remove_operation, set_paused, snapshot_operation,
};

fn jstr_opt(env: &mut JNIEnv, s: &JString) -> Option<String> {
    if s.is_null() {
        None
    } else {
        env.get_string(s).ok().map(|js| js.into())
    }
}

fn jstr_req(env: &mut JNIEnv, s: &JString) -> String {
    jstr_opt(env, s).unwrap_or_default()
}

fn jstring_array_to_vec(env: &mut JNIEnv, arr: &JObjectArray) -> Vec<String> {
    if arr.is_null() {
        return Vec::new();
    }
    let len = env.get_array_length(arr).unwrap_or(0);
    let mut out = Vec::with_capacity(len as usize);
    for i in 0..len {
        if let Ok(obj) = env.get_object_array_element(arr, i) {
            let jstr = JString::from(obj);
            if let Some(s) = jstr_opt(env, &jstr) {
                out.push(s);
            }
        }
    }
    out
}

fn json_escape(s: &str) -> String {
    let mut out = String::with_capacity(s.len() + 8);
    for c in s.chars() {
        match c {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if (c as u32) < 0x20 => {
                out.push_str(&format!("\\u{:04x}", c as u32));
            }
            c => out.push(c),
        }
    }
    out
}

fn new_jstring<'local>(env: &mut JNIEnv<'local>, s: &str) -> jni::sys::jstring {
    env.new_string(s)
        .map(|js| js.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn throw_runtime(env: &mut JNIEnv, msg: &str) {
    let _ = env.throw_new("java/lang/RuntimeException", msg);
}

fn run_guarded<F, R>(env: &mut JNIEnv, f: F) -> Option<R>
where
    F: FnOnce(&mut JNIEnv) -> Result<R, String>,
{
    let res = panic::catch_unwind(AssertUnwindSafe(|| f(env)));
    match res {
        Ok(Ok(val)) => Some(val),
        Ok(Err(err)) => {
            throw_runtime(env, &err);
            None
        }
        Err(_) => {
            throw_runtime(env, "Native Rust panic intercepted safely");
            None
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeCreateOperation(
    _env: JNIEnv,
    _cls: JClass,
    total_bytes: jlong,
    total_entries: jint,
) -> jlong {
    let op = create_operation(total_bytes.max(0) as u64, total_entries.max(0) as u32);
    op.id as jlong
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativePollOperationJson(
    mut env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
) -> jni::sys::jstring {
    let Some(snap) = snapshot_operation(op_id as u64) else {
        return new_jstring(&mut env, "");
    };
    let json = format!(
        "{{\"id\":{},\"bytesProcessed\":{},\"totalBytes\":{},\"entriesProcessed\":{},\"totalEntries\":{},\"bytesPerSec\":{},\"state\":{},\"currentEntry\":\"{}\",\"error\":\"{}\"}}",
        snap.id,
        snap.bytes_processed,
        snap.total_bytes,
        snap.entries_processed,
        snap.total_entries,
        snap.bytes_per_sec,
        snap.state,
        json_escape(&snap.current_entry),
        json_escape(&snap.error_message),
    );
    new_jstring(&mut env, &json)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeCancelOperation(
    _env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
) {
    cancel_operation(op_id as u64);
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeSetPaused(
    _env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
    paused: jboolean,
) {
    set_paused(op_id as u64, paused == JNI_TRUE);
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeReleaseOperation(
    _env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
) {
    remove_operation(op_id as u64);
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeListArchiveFd(
    mut env: JNIEnv,
    _cls: JClass,
    fd: jint,
    hint_name: JString,
    password: JString,
    encoding: JString,
) -> jni::sys::jstring {
    let hint = jstr_req(&mut env, &hint_name);
    let pwd = jstr_opt(&mut env, &password);
    let enc = jstr_opt(&mut env, &encoding).unwrap_or_else(|| "UTF-8".to_string());

    let out = run_guarded(&mut env, |_| {
        let (fmt, entries) =
            list_archive_fd(fd, &hint, pwd.as_deref(), &enc).map_err(|e| e.to_string())?;
        let mut json = String::with_capacity(entries.len() * 128 + 64);
        json.push_str(&format!("{{\"format\":\"{}\",\"entries\":[", fmt.as_str()));
        for (idx, ent) in entries.iter().enumerate() {
            if idx > 0 {
                json.push(',');
            }
            json.push_str(&format!(
                "{{\"path\":\"{}\",\"name\":\"{}\",\"isDir\":{},\"size\":{},\"compressedSize\":{},\"crc32\":{},\"modified\":{},\"encrypted\":{},\"method\":\"{}\"}}",
                json_escape(&ent.path),
                json_escape(&ent.name),
                ent.is_dir,
                ent.size,
                ent.compressed_size,
                ent.crc32,
                ent.modified_secs,
                ent.is_encrypted,
                json_escape(&ent.method)
            ));
        }
        json.push_str("]}");
        Ok(json)
    });

    match out {
        Some(json) => new_jstring(&mut env, &json),
        None => std::ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeExtractArchiveFd(
    mut env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
    fd: jint,
    hint_name: JString,
    dest_dir: JString,
    selected_entries: JObjectArray,
    password: JString,
    encoding: JString,
    overwrite: jboolean,
) {
    let hint = jstr_req(&mut env, &hint_name);
    let dest = jstr_req(&mut env, &dest_dir);
    let selected = jstring_array_to_vec(&mut env, &selected_entries);
    let pwd = jstr_opt(&mut env, &password);
    let enc = jstr_opt(&mut env, &encoding).unwrap_or_else(|| "UTF-8".to_string());
    let op = progress::get_operation(op_id as u64);

    let _ = run_guarded(&mut env, |_| {
        let sel_slice = if selected.is_empty() {
            None
        } else {
            Some(selected.as_slice())
        };
        extract_archive_fd(
            fd,
            &hint,
            &dest,
            sel_slice,
            pwd.as_deref(),
            &enc,
            overwrite == JNI_TRUE,
            op.as_deref(),
        )
        .map_err(|e| e.to_string())
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeTestArchiveFd(
    mut env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
    fd: jint,
    hint_name: JString,
    password: JString,
    encoding: JString,
) -> jlong {
    let hint = jstr_req(&mut env, &hint_name);
    let pwd = jstr_opt(&mut env, &password);
    let enc = jstr_opt(&mut env, &encoding).unwrap_or_else(|| "UTF-8".to_string());
    let op = progress::get_operation(op_id as u64);

    run_guarded(&mut env, |_| {
        test_archive_fd(fd, &hint, pwd.as_deref(), &enc, op.as_deref())
            .map(|v| v as jlong)
            .map_err(|e| e.to_string())
    })
    .unwrap_or(-1)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeReadEntryBytesFd<'local>(
    mut env: JNIEnv<'local>,
    _cls: JClass<'local>,
    fd: jint,
    hint_name: JString<'local>,
    entry_path: JString<'local>,
    password: JString<'local>,
    max_bytes: jint,
) -> JByteArray<'local> {
    let hint = jstr_req(&mut env, &hint_name);
    let entry = jstr_req(&mut env, &entry_path);
    let pwd = jstr_opt(&mut env, &password);
    let limit = (max_bytes.max(1024)) as usize;

    let res = run_guarded(&mut env, |_| {
        read_entry_bytes_fd(fd, &hint, &entry, pwd.as_deref(), limit).map_err(|e| e.to_string())
    });

    match res {
        Some(bytes) => env
            .byte_array_from_slice(&bytes)
            .unwrap_or_else(|_| JByteArray::default()),
        None => JByteArray::default(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeCreateArchive(
    mut env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
    output_fd: jint,
    output_path: JString,
    source_paths: JObjectArray,
    format_str: JString,
    level: jint,
    method: JString,
    solid: jboolean,
    threads: jint,
    password: JString,
    encrypt_headers: jboolean,
    split_size_bytes: jlong,
    buffer_size: jint,
) {
    let out_path = jstr_req(&mut env, &output_path);
    let sources = jstring_array_to_vec(&mut env, &source_paths);
    let fmt_name = jstr_req(&mut env, &format_str);
    let method_str = jstr_opt(&mut env, &method).unwrap_or_else(|| "DEFLATE".to_string());
    let pwd = jstr_opt(&mut env, &password);
    let op = progress::get_operation(op_id as u64);

    let format = match fmt_name.to_ascii_uppercase().as_str() {
        "7Z" => ArchiveFormat::SevenZ,
        "TAR" => ArchiveFormat::Tar,
        "TAR.GZ" | "TGZ" => ArchiveFormat::TarGz,
        "TAR.BZ2" | "TBZ2" => ArchiveFormat::TarBz2,
        "TAR.XZ" | "TXZ" => ArchiveFormat::TarXz,
        "TAR.ZST" | "TZST" => ArchiveFormat::TarZst,
        "GZ" | "GZIP" => ArchiveFormat::Gz,
        "BZ2" | "BZIP2" => ArchiveFormat::Bz2,
        "XZ" => ArchiveFormat::Xz,
        "ZST" | "ZSTD" => ArchiveFormat::Zst,
        _ => ArchiveFormat::Zip,
    };

    let config = CompressionConfig {
        format,
        level: level.clamp(0, 9) as u32,
        method: method_str,
        solid: solid == JNI_TRUE,
        threads: threads.clamp(1, 16) as u32,
        password: pwd,
        encrypt_headers: encrypt_headers == JNI_TRUE,
        split_size_bytes: split_size_bytes.max(0) as u64,
        encoding: "UTF-8".to_string(),
        buffer_size: (buffer_size as usize).clamp(64 * 1024, 512 * 1024),
    };

    let fd_opt = if output_fd >= 0 { Some(output_fd) } else { None };
    let _ = run_guarded(&mut env, |_| {
        create_archive_from_paths(fd_opt, &out_path, &sources, &config, op.as_deref())
            .map_err(|e| e.to_string())
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeModifyArchive(
    mut env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
    archive_path: JString,
    delete_entries: JObjectArray,
    add_source_paths: JObjectArray,
    add_entry_names: JObjectArray,
    password: JString,
) {
    let arc_path = jstr_req(&mut env, &archive_path);
    let deletes = jstring_array_to_vec(&mut env, &delete_entries);
    let add_srcs = jstring_array_to_vec(&mut env, &add_source_paths);
    let add_names = jstring_array_to_vec(&mut env, &add_entry_names);
    let pwd = jstr_opt(&mut env, &password);
    let op = progress::get_operation(op_id as u64);

    let add_pairs: Vec<(String, String)> = add_srcs.into_iter().zip(add_names).collect();
    let fmt = ArchiveFormat::from_extension(&arc_path);

    let _ = run_guarded(&mut env, |_| match fmt {
        ArchiveFormat::Zip => {
            modify_zip_entries(&arc_path, &deletes, &add_pairs, pwd.as_deref(), op.as_deref())
                .map_err(|e| e.to_string())
        }
        ArchiveFormat::SevenZ => {
            modify_7z_entries(&arc_path, &deletes, &add_pairs, pwd.as_deref(), op.as_deref())
                .map_err(|e| e.to_string())
        }
        _ => Err("In-place modification is only supported for ZIP and 7Z archives".to_string()),
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeComputeHashesFd(
    mut env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
    fd: jint,
) -> jni::sys::jstring {
    let op = progress::get_operation(op_id as u64);
    let res = run_guarded(&mut env, |_| {
        let h = compute_hashes_from_fd(fd, op.as_deref()).map_err(|e| e.to_string())?;
        Ok(format!(
            "{{\"md5\":\"{}\",\"sha1\":\"{}\",\"sha256\":\"{}\",\"sha512\":\"{}\",\"blake3\":\"{}\",\"crc32\":\"{}\",\"bytesHashed\":{}}}",
            h.md5, h.sha1, h.sha256, h.sha512, h.blake3, h.crc32, h.bytes_hashed
        ))
    });
    match res {
        Some(json) => new_jstring(&mut env, &json),
        None => std::ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeAnalyzeDirectory(
    mut env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
    root_path: JString,
) -> jni::sys::jstring {
    let root = jstr_req(&mut env, &root_path);
    let op = progress::get_operation(op_id as u64);
    let res = run_guarded(&mut env, |_| {
        let stats = analyze_directory(&root, op.as_deref()).map_err(|e| e.to_string())?;
        let mut json = format!(
            "{{\"totalBytes\":{},\"fileCount\":{},\"dirCount\":{},\"archivesBytes\":{},\"mediaBytes\":{},\"apksBytes\":{},\"documentsBytes\":{},\"codeBytes\":{},\"otherBytes\":{},\"topItems\":[",
            stats.total_bytes,
            stats.file_count,
            stats.dir_count,
            stats.categories.archives_bytes,
            stats.categories.media_bytes,
            stats.categories.apks_bytes,
            stats.categories.documents_bytes,
            stats.categories.code_bytes,
            stats.categories.other_bytes,
        );
        for (idx, item) in stats.top_items.iter().enumerate() {
            if idx > 0 {
                json.push(',');
            }
            json.push_str(&format!(
                "{{\"path\":\"{}\",\"name\":\"{}\",\"size\":{},\"isDir\":{},\"childCount\":{}}}",
                json_escape(&item.path),
                json_escape(&item.name),
                item.size,
                item.is_dir,
                item.child_count
            ));
        }
        json.push_str("]}");
        Ok(json)
    });
    match res {
        Some(json) => new_jstring(&mut env, &json),
        None => std::ptr::null_mut(),
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_arca_expressive_core_NativeArchiveEngine_nativeFindDuplicates(
    mut env: JNIEnv,
    _cls: JClass,
    op_id: jlong,
    root_path: JString,
    min_size: jlong,
) -> jni::sys::jstring {
    let root = jstr_req(&mut env, &root_path);
    let op = progress::get_operation(op_id as u64);
    let res = run_guarded(&mut env, |_| {
        let groups =
            find_duplicates(&root, min_size.max(1) as u64, op.as_deref()).map_err(|e| e.to_string())?;
        let mut json = String::from("[");
        for (idx, g) in groups.iter().enumerate() {
            if idx > 0 {
                json.push(',');
            }
            json.push_str(&format!(
                "{{\"blake3\":\"{}\",\"fileSize\":{},\"paths\":[",
                g.blake3_hash, g.file_size
            ));
            for (p_idx, p) in g.paths.iter().enumerate() {
                if p_idx > 0 {
                    json.push(',');
                }
                json.push_str(&format!("\"{}\"", json_escape(p)));
            }
            json.push_str("]}");
        }
        json.push(']');
        Ok(json)
    });
    match res {
        Some(json) => new_jstring(&mut env, &json),
        None => std::ptr::null_mut(),
    }
}
