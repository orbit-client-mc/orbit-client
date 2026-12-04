//! Replacing a file without ever leaving it half written.

use std::fs;
use std::io::{self, Write};
use std::path::Path;

/// Writes `content` next to `path`, flushes it to disk and renames it over `path`, creating the
/// folder when needed. On failure `path` is left as it was.
pub fn replace(path: &Path, content: &[u8]) -> io::Result<()> {
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent)?;
    }
    let mut part = path.as_os_str().to_owned();
    part.push(".pvpclient-part");
    fs::File::create(&part)
        .and_then(|mut file| file.write_all(content).and_then(|()| file.sync_all()))
        .and_then(|()| fs::rename(&part, path))
        .inspect_err(|_| {
            // Best effort: the write's own error is the one worth reporting.
            let _ = fs::remove_file(&part);
        })
}
