//! `options.txt`, the game's settings: one `key:value` per line.
//!
//! Only the 1.8 format is imported. 1.13 and later name keys (`key_key.attack:key.mouse.left`
//! instead of `-100`) and 1.9 and later add a `version` line; 1.8.9 would misread both.

use std::collections::HashMap;

/// The lines naming the selected resource packs; they only make sense if those packs are there.
const PACK_KEYS: [&str; 2] = ["resourcePacks", "incompatibleResourcePacks"];
/// Besides the `key_` lines, what belongs to how the player moves and aims.
const CONTROL_KEYS: [&str; 3] = ["mouseSensitivity", "invertYMouse", "touchscreen"];

/// Which of the source's lines to take.
#[derive(Debug, Clone, Copy, Default)]
pub struct Wanted {
    /// Key bindings, sensitivity and mouse.
    pub controls: bool,
    /// Everything else: video, sound, chat, language.
    pub options: bool,
    pub selected_packs: bool,
}

impl Wanted {
    fn takes(self, key: &str) -> bool {
        if PACK_KEYS.contains(&key) {
            self.selected_packs
        } else if key.starts_with("key_") || CONTROL_KEYS.contains(&key) {
            self.controls
        } else {
            self.options
        }
    }
}

/// The lines as the game reads them: Java also ends one at a lone carriage return.
fn lines(text: &str) -> impl Iterator<Item = &str> {
    text.split(['\r', '\n']).filter(|line| !line.is_empty())
}

/// The file names of the resource packs the settings have selected.
pub fn selected_packs(text: &str) -> Vec<String> {
    lines(text)
        .find_map(|line| line.strip_prefix("resourcePacks:"))
        .and_then(|list| serde_json::from_str(list).ok())
        .unwrap_or_default()
}

/// What Windows-1252 puts in `0x80..=0x9F`, where it differs from Latin-1.
const CP1252_HIGH: [char; 32] = [
    '\u{20AC}', '\u{81}', '\u{201A}', '\u{192}', '\u{201E}', '\u{2026}', '\u{2020}', '\u{2021}',
    '\u{2C6}', '\u{2030}', '\u{160}', '\u{2039}', '\u{152}', '\u{8D}', '\u{17D}', '\u{8F}',
    '\u{90}', '\u{2018}', '\u{2019}', '\u{201C}', '\u{201D}', '\u{2022}', '\u{2013}', '\u{2014}',
    '\u{2DC}', '\u{2122}', '\u{161}', '\u{203A}', '\u{153}', '\u{9D}', '\u{17E}', '\u{178}',
];

/// A game on Java 8 writes in the system's charset (Windows-1252 here), one on Java 18 or later in
/// UTF-8. The client runs on Java 21, so the result is always UTF-8.
pub fn decode(bytes: &[u8]) -> String {
    match std::str::from_utf8(bytes) {
        Ok(text) => text.to_owned(),
        Err(_) => bytes
            .iter()
            .map(|&byte| match byte {
                0x80..=0x9F => CP1252_HIGH[usize::from(byte - 0x80)],
                _ => char::from(byte),
            })
            .collect(),
    }
}

/// Whether the file was written by a 1.8 (or 1.7) game.
pub fn is_1_8_format(text: &str) -> bool {
    let mut has_numbered_keys = false;
    for line in lines(text) {
        let Some((key, value)) = line.split_once(':') else {
            continue;
        };
        if key == "version" || (key.starts_with("key_") && value.starts_with("key.")) {
            return false;
        }
        if key == "key_key.attack" {
            has_numbered_keys = value.trim().parse::<i32>().is_ok();
        }
    }
    has_numbered_keys
}

/// The instance's settings with the wanted values of the source on top. Every other line of the
/// instance is kept.
pub fn merge(source: &str, instance: Option<&str>, wanted: Wanted) -> String {
    // In the order the keys first appear; a repeated one takes its last value, as in the game.
    let mut order = Vec::new();
    let mut incoming: HashMap<&str, String> = HashMap::new();
    for (key, value) in lines(source).filter_map(|line| line.split_once(':')) {
        if !wanted.takes(key) {
            continue;
        }
        let value = if key == "lang" {
            language_code(value)
        } else {
            value.to_owned()
        };
        if incoming.insert(key, format!("{key}:{value}")).is_none() {
            order.push(key);
        }
    }

    let mut merged = Vec::new();
    for line in lines(instance.unwrap_or_default()) {
        let replacement = line
            .split_once(':')
            .and_then(|(key, _)| incoming.remove(key));
        merged.push(replacement.unwrap_or_else(|| line.to_owned()));
    }
    merged.extend(order.into_iter().filter_map(|key| incoming.remove(key)));
    merged.iter().map(|line| format!("{line}\n")).collect()
}

/// 1.8.9 names its language files `es_ES`; some clients write `es_es`, which it would not find.
fn language_code(value: &str) -> String {
    match value.split_once('_') {
        Some((language, region))
            if region.len() == 2 && region.chars().all(|c| c.is_ascii_lowercase()) =>
        {
            format!("{language}_{}", region.to_ascii_uppercase())
        }
        _ => value.to_owned(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const ALL: Wanted = Wanted {
        controls: true,
        options: true,
        selected_packs: true,
    };
    const NO_PACKS: Wanted = Wanted {
        selected_packs: false,
        ..ALL
    };

    const OLD: &str = "invertYMouse:false\nfov:0.75\nkey_key.attack:-100\n";

    #[test]
    fn accepts_the_numbered_keys_of_1_8() {
        assert!(is_1_8_format(OLD));
    }

    #[test]
    fn rejects_a_file_with_a_version_line() {
        assert!(!is_1_8_format("version:3955\nkey_key.attack:-100\n"));
    }

    #[test]
    fn rejects_named_keys() {
        assert!(!is_1_8_format("key_key.attack:key.mouse.left\n"));
        assert!(!is_1_8_format(
            "key_key.attack:-100\nkey_key.use:key.mouse.right\n"
        ));
    }

    #[test]
    fn rejects_a_file_without_keys() {
        assert!(!is_1_8_format("fov:0.5\n"));
        assert!(!is_1_8_format(""));
    }

    #[test]
    fn keeps_utf_8_as_it_is() {
        assert_eq!(decode("a:§b".as_bytes()), "a:§b");
    }

    #[test]
    fn reads_windows_1252_when_the_file_is_not_utf_8() {
        assert_eq!(decode(b"a:\xA7b\x80"), "a:§b€");
    }

    #[test]
    fn source_values_replace_the_instance_ones_and_the_rest_stays() {
        let merged = merge("fov:1.0\nnew:2\n", Some("fov:0.5\nkey_zoom:46\n"), NO_PACKS);

        assert_eq!(merged, "fov:1.0\nkey_zoom:46\nnew:2\n");
    }

    #[test]
    fn without_an_instance_file_the_source_is_used() {
        assert_eq!(merge("fov:1.0\n", None, ALL), "fov:1.0\n");
    }

    #[test]
    fn selected_packs_stay_unless_the_packs_come_along() {
        let source = "resourcePacks:[\"a.zip\"]\nfov:1.0\n";
        let instance = "resourcePacks:[\"b.zip\"]\n";

        assert_eq!(
            merge(source, Some(instance), NO_PACKS),
            "resourcePacks:[\"b.zip\"]\nfov:1.0\n"
        );
        assert_eq!(
            merge(source, Some(instance), ALL),
            "resourcePacks:[\"a.zip\"]\nfov:1.0\n"
        );
    }

    #[test]
    fn takes_controls_and_other_options_separately() {
        let source = "fov:1.0\nmouseSensitivity:0.3\nkey_key.jump:57\n";
        let instance = "fov:0.5\nmouseSensitivity:0.9\nkey_key.jump:44\n";
        let controls = Wanted {
            controls: true,
            ..Wanted::default()
        };
        let options = Wanted {
            options: true,
            ..Wanted::default()
        };

        assert_eq!(
            merge(source, Some(instance), controls),
            "fov:0.5\nmouseSensitivity:0.3\nkey_key.jump:57\n"
        );
        assert_eq!(
            merge(source, Some(instance), options),
            "fov:1.0\nmouseSensitivity:0.9\nkey_key.jump:44\n"
        );
    }

    #[test]
    fn reads_the_selected_packs() {
        assert_eq!(
            selected_packs("fov:1\nresourcePacks:[\"! b a.zip\"]\n"),
            ["! b a.zip"]
        );
        assert!(selected_packs("resourcePacks:broken\n").is_empty());
        assert!(selected_packs("fov:1\n").is_empty());
    }

    #[test]
    fn a_lone_carriage_return_does_not_smuggle_a_line_past_the_filter() {
        let options = Wanted {
            options: true,
            ..Wanted::default()
        };

        assert_eq!(merge("fov:1\rkey_key.jump:30\n", None, options), "fov:1\n");
        assert!(!is_1_8_format("key_key.attack:-100\rversion:3955\n"));
    }

    #[test]
    fn the_last_value_of_a_repeated_key_wins_as_in_the_game() {
        assert_eq!(merge("fov:1\nfov:2\n", Some("fov:0\n"), ALL), "fov:2\n");
    }

    #[test]
    fn writes_the_language_the_way_1_8_names_it() {
        assert_eq!(merge("lang:es_es\n", None, ALL), "lang:es_ES\n");
        assert_eq!(merge("lang:en_US\n", None, ALL), "lang:en_US\n");
    }

    #[test]
    fn keeps_colons_inside_a_value() {
        assert_eq!(
            merge("lastServer:host:25566\n", None, ALL),
            "lastServer:host:25566\n"
        );
    }
}
