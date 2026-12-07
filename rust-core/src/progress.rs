use std::collections::HashMap;
use std::io::{self, Read, Write};
use std::sync::atomic::{AtomicBool, AtomicU32, AtomicU64, AtomicU8, Ordering};
use std::sync::{Arc, OnceLock, RwLock};
use std::thread;
use std::time::{Duration, Instant};

pub const IO_BUFFER_SIZE: usize = 128 * 1024; // 128 KB fixed streaming buffer (< 35 MB total RAM)

#[repr(u8)]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum OperationState {
    Running = 0,
    Paused = 1,
    Completed = 2,
    Failed = 3,
    Cancelled = 4,
}

impl From<u8> for OperationState {
    fn from(v: u8) -> Self {
        match v {
            0 => OperationState::Running,
            1 => OperationState::Paused,
            2 => OperationState::Completed,
            3 => OperationState::Failed,
            4 => OperationState::Cancelled,
            _ => OperationState::Failed,
        }
    }
}

pub struct OperationProgress {
    pub id: u64,
    pub bytes_processed: AtomicU64,
    pub total_bytes: AtomicU64,
    pub entries_processed: AtomicU32,
    pub total_entries: AtomicU32,
    pub state: AtomicU8,
    pub cancel_requested: AtomicBool,
    pub pause_requested: AtomicBool,
    pub current_entry: RwLock<String>,
    pub error_message: RwLock<String>,
    started_at: Instant,
}

impl OperationProgress {
    pub fn new(id: u64, total_bytes: u64, total_entries: u32) -> Self {
        Self {
            id,
            bytes_processed: AtomicU64::new(0),
            total_bytes: AtomicU64::new(total_bytes),
            entries_processed: AtomicU32::new(0),
            total_entries: AtomicU32::new(total_entries),
            state: AtomicU8::new(OperationState::Running as u8),
            cancel_requested: AtomicBool::new(false),
            pause_requested: AtomicBool::new(false),
            current_entry: RwLock::new(String::new()),
            error_message: RwLock::new(String::new()),
            started_at: Instant::now(),
        }
    }

    pub fn set_current_entry(&self, name: &str) {
        if let Ok(mut guard) = self.current_entry.write() {
            guard.clear();
            guard.push_str(name);
        }
    }

    pub fn set_total_bytes(&self, total: u64) {
        self.total_bytes.store(total, Ordering::Relaxed);
    }

    pub fn set_total_entries(&self, total: u32) {
        self.total_entries.store(total, Ordering::Relaxed);
    }

    pub fn add_bytes(&self, delta: u64) {
        self.bytes_processed.fetch_add(delta, Ordering::Relaxed);
    }

    pub fn inc_entries(&self) {
        self.entries_processed.fetch_add(1, Ordering::Relaxed);
    }

    pub fn mark_completed(&self) {
        self.state
            .store(OperationState::Completed as u8, Ordering::Release);
    }

    pub fn mark_cancelled(&self) {
        self.state
            .store(OperationState::Cancelled as u8, Ordering::Release);
    }

    pub fn mark_failed(&self, err: &str) {
        if let Ok(mut guard) = self.error_message.write() {
            guard.clear();
            guard.push_str(err);
        }
        self.state
            .store(OperationState::Failed as u8, Ordering::Release);
    }

    pub fn check_pause_or_cancel(&self) -> io::Result<()> {
        if self.cancel_requested.load(Ordering::Acquire) {
            self.mark_cancelled();
            return Err(io::Error::new(
                io::ErrorKind::Interrupted,
                "Operation cancelled by user",
            ));
        }
        while self.pause_requested.load(Ordering::Acquire) {
            self.state
                .store(OperationState::Paused as u8, Ordering::Release);
            if self.cancel_requested.load(Ordering::Acquire) {
                self.mark_cancelled();
                return Err(io::Error::new(
                    io::ErrorKind::Interrupted,
                    "Operation cancelled by user",
                ));
            }
            thread::sleep(Duration::from_millis(50));
        }
        let current = self.state.load(Ordering::Acquire);
        if current == OperationState::Paused as u8 {
            self.state
                .store(OperationState::Running as u8, Ordering::Release);
        }
        Ok(())
    }

    pub fn elapsed_secs(&self) -> f64 {
        self.started_at.elapsed().as_secs_f64().max(0.001)
    }

    pub fn bytes_per_sec(&self) -> u64 {
        let processed = self.bytes_processed.load(Ordering::Relaxed);
        ((processed as f64) / self.elapsed_secs()) as u64
    }
}

pub struct ProgressSnapshot {
    pub id: u64,
    pub bytes_processed: u64,
    pub total_bytes: u64,
    pub entries_processed: u32,
    pub total_entries: u32,
    pub bytes_per_sec: u64,
    pub state: u8,
    pub current_entry: String,
    pub error_message: String,
}

static REGISTRY: OnceLock<RwLock<HashMap<u64, Arc<OperationProgress>>>> = OnceLock::new();
static NEXT_OP_ID: AtomicU64 = AtomicU64::new(1);

fn registry() -> &'static RwLock<HashMap<u64, Arc<OperationProgress>>> {
    REGISTRY.get_or_init(|| RwLock::new(HashMap::new()))
}

pub fn create_operation(total_bytes: u64, total_entries: u32) -> Arc<OperationProgress> {
    let id = NEXT_OP_ID.fetch_add(1, Ordering::Relaxed);
    let op = Arc::new(OperationProgress::new(id, total_bytes, total_entries));
    if let Ok(mut map) = registry().write() {
        map.insert(id, Arc::clone(&op));
    }
    op
}

pub fn get_operation(id: u64) -> Option<Arc<OperationProgress>> {
    registry().read().ok()?.get(&id).cloned()
}

pub fn remove_operation(id: u64) {
    if let Ok(mut map) = registry().write() {
        map.remove(&id);
    }
}

pub fn snapshot_operation(id: u64) -> Option<ProgressSnapshot> {
    let op = get_operation(id)?;
    let current_entry = op
        .current_entry
        .read()
        .map(|g| g.clone())
        .unwrap_or_default();
    let error_message = op
        .error_message
        .read()
        .map(|g| g.clone())
        .unwrap_or_default();
    Some(ProgressSnapshot {
        id: op.id,
        bytes_processed: op.bytes_processed.load(Ordering::Relaxed),
        total_bytes: op.total_bytes.load(Ordering::Relaxed),
        entries_processed: op.entries_processed.load(Ordering::Relaxed),
        total_entries: op.total_entries.load(Ordering::Relaxed),
        bytes_per_sec: op.bytes_per_sec(),
        state: op.state.load(Ordering::Acquire),
        current_entry,
        error_message,
    })
}

pub fn cancel_operation(id: u64) {
    if let Some(op) = get_operation(id) {
        op.cancel_requested.store(true, Ordering::Release);
    }
}

pub fn set_paused(id: u64, paused: bool) {
    if let Some(op) = get_operation(id) {
        op.pause_requested.store(paused, Ordering::Release);
    }
}

/// Streaming copy with fixed 128 KB stack/heap buffer and pause/cancel support
pub fn copy_with_progress<R: Read + ?Sized, W: Write + ?Sized>(
    reader: &mut R,
    writer: &mut W,
    progress: Option<&OperationProgress>,
    buf_size: usize,
) -> io::Result<u64> {
    let clamped = buf_size.clamp(64 * 1024, 512 * 1024);
    let mut buf = vec![0u8; clamped];
    let mut total = 0u64;
    loop {
        if let Some(p) = progress {
            p.check_pause_or_cancel()?;
        }
        let n = reader.read(&mut buf)?;
        if n == 0 {
            break;
        }
        writer.write_all(&buf[..n])?;
        total += n as u64;
        if let Some(p) = progress {
            p.add_bytes(n as u64);
        }
    }
    Ok(total)
}
