//! Which names a modpack may give to what it writes. A path from a pack is used only after
//! [`instance_path`] accepted it.

use std::collections::HashMap;
use std::path::PathBuf;

/// The longest relative path, counted as Windows counts it (UTF-16 units). The instance folder
/// already takes about 70 of the 260 Windows allows without special handling.
pub const MAX_PATH_UNITS: usize = 180;
const MAX_NAME_BYTES: usize = 255;
const FORBIDDEN: &[char] = &['\\', '/', ':', '*', '?', '"', '<', '>', '|'];
const DEVICES: &[&str] = &["con", "prn", "aux", "nul", "conin$", "conout$"];
const NUMBERED_DEVICES: &[&str] = &["com", "lpt"];
/// What a double click in Explorer would run. The game needs none of them.
const CLICK_TO_RUN: &[&str] = &[
    "exe",
    "bat",
    "cmd",
    "com",
    "scr",
    "ps1",
    "vbs",
    "lnk",
    "msi",
    "hta",
    "pif",
    "wsf",
    "wsh",
    "jse",
    "vbe",
    "reg",
    "msp",
    "cpl",
    "msc",
    "chm",
    "appref-ms",
    // Opening the folder that holds one can already make Explorer call a server.
    "url",
    "scf",
    "library-ms",
    "searchconnector-ms",
];
/// What only the launcher and the game write at the top of an instance.
const LAUNCHER_NAMES: &[&str] = &[".pvpclient", "logs", "pack.json", "instance.json"];
/// How the short name Windows may give `.pvpclient` starts; writing to it writes into that folder.
const SHORT_WORK_NAME: &[u8] = b"pvpcli~";

/// Whether Windows takes `name` for a device, which it does whatever extension follows.
pub(crate) fn is_device(name: &str) -> bool {
    let stem = name.split('.').next().unwrap_or_default();
    let stem = stem.trim_end_matches(' ').to_ascii_lowercase();
    if DEVICES.contains(&stem.as_str()) {
        return true;
    }
    NUMBERED_DEVICES.iter().any(|device| {
        let mut rest = stem.strip_prefix(device).unwrap_or_default().chars();
        matches!(
            (rest.next(), rest.next()),
            (Some('0'..='9' | '¹' | '²' | '³'), None)
        )
    })
}

fn is_plain_part(name: &str) -> bool {
    !name.is_empty()
        && name != "."
        && name != ".."
        && name.len() <= MAX_NAME_BYTES
        && !name.ends_with(['.', ' '])
        && !name
            .chars()
            .any(|c| c.is_control() || FORBIDDEN.contains(&c))
        && !is_device(name)
}

fn is_short_enough(path: &str) -> bool {
    path.encode_utf16().count() <= MAX_PATH_UNITS
}

/// One file or folder name that stays where it is put. Wider than the names Mojang uses: mods and
/// resource packs carry spaces, brackets and other alphabets.
pub(crate) fn is_file_name(name: &str) -> bool {
    is_short_enough(name) && is_plain_part(name)
}

/// The path, written with `/` and relative to an instance folder, ready to join to it. `None` for
/// whatever could leave the folder or means something else to Windows.
pub fn instance_path(path: &str) -> Option<PathBuf> {
    (is_short_enough(path) && path.split('/').all(is_plain_part)).then(|| path.split('/').collect())
}

/// Whether the path is, or is inside, something a pack must never write.
pub fn is_launcher_path(path: &str) -> bool {
    let top = path.split('/').next().unwrap_or_default();
    let is_short_name = top
        .as_bytes()
        .get(..SHORT_WORK_NAME.len())
        .is_some_and(|start| start.eq_ignore_ascii_case(SHORT_WORK_NAME));
    is_short_name
        || LAUNCHER_NAMES
            .iter()
            .any(|name| top.eq_ignore_ascii_case(name))
}

pub fn is_click_to_run(path: &str) -> bool {
    let name = path.rsplit('/').next().unwrap_or_default();
    name.rsplit_once('.').is_some_and(|(_, extension)| {
        CLICK_TO_RUN
            .iter()
            .any(|known| extension.eq_ignore_ascii_case(known))
    })
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Kind {
    File,
    Folder,
}

/// The files seen so far, as Windows would see them: without case, and where a name cannot be both
/// a file and a folder.
#[derive(Debug, Default)]
pub struct PathSet(HashMap<String, Kind>);

impl PathSet {
    /// `false`, changing nothing, when the file cannot exist next to the ones already there.
    pub fn insert(&mut self, path: &str) -> bool {
        let path = path.to_lowercase();
        if self.0.contains_key(&path) {
            return false;
        }
        let folders: Vec<&str> = path.match_indices('/').map(|(at, _)| &path[..at]).collect();
        if folders.iter().any(|f| self.0.get(*f) == Some(&Kind::File)) {
            return false;
        }
        for folder in folders {
            self.0.insert(folder.to_owned(), Kind::Folder);
        }
        self.0.insert(path, Kind::File);
        true
    }
}

#[cfg(test)]
#[path = "path_tests.rs"]
mod tests;
