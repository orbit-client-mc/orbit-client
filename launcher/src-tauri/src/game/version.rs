//! A Minecraft release the launcher can play with Fabric: 1.14 and newer.

use std::fmt;

const FIRST_FABRIC_MINOR: u8 = 14;
const FIRST_YEAR_MAJOR: u8 = 26;

/// `1.N[.N]` from 1.14 on, or `26.N[.N]` and later, when releases started to be named by year. It
/// becomes part of folder names and addresses, so only that exact shape is read.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub struct GameVersion {
    major: u8,
    minor: u8,
    patch: Option<u8>,
}

impl GameVersion {
    /// For the versions written in the code: `major.minor`, with no patch.
    pub(crate) const fn release(major: u8, minor: u8) -> Self {
        Self {
            major,
            minor,
            patch: None,
        }
    }

    pub fn parse(text: &str) -> Option<Self> {
        let mut parts = text.split('.');
        let major = number(parts.next()?)?;
        let minor = number(parts.next()?)?;
        let patch = match parts.next() {
            Some(part) => Some(number(part)?),
            None => None,
        };
        let is_playable = (major == 1 && minor >= FIRST_FABRIC_MINOR) || major >= FIRST_YEAR_MAJOR;
        (parts.next().is_none() && is_playable).then_some(Self {
            major,
            minor,
            patch,
        })
    }

    /// The Java Mojang asks for. It is what is needed before the version's own metadata is there,
    /// which then has the last word.
    pub fn java_major(self) -> u32 {
        let patch = self.patch.unwrap_or(0);
        match (self.major, self.minor) {
            (1, 0..=16) => 8,
            (1, 17) => 16,
            (1, 18 | 19) => 17,
            (1, 20) if patch <= 4 => 17,
            (1, _) => 21,
            _ => 25,
        }
    }
}

/// One or two digits, written the only way a release writes them.
fn number(text: &str) -> Option<u8> {
    let is_canonical = matches!(text.len(), 1 | 2)
        && text.bytes().all(|b| b.is_ascii_digit())
        && !(text.len() == 2 && text.starts_with('0'));
    is_canonical.then(|| text.parse().ok()).flatten()
}

impl fmt::Display for GameVersion {
    fn fmt(&self, out: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(out, "{}.{}", self.major, self.minor)?;
        match self.patch {
            Some(patch) => write!(out, ".{patch}"),
            None => Ok(()),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn each_release_asks_for_the_java_mojang_ships_it_with() {
        for (version, java) in [
            ("1.14", 8),
            ("1.16.5", 8),
            ("1.17", 16),
            ("1.17.1", 16),
            ("1.18", 17),
            ("1.19.4", 17),
            ("1.20", 17),
            ("1.20.4", 17),
            ("1.20.5", 21),
            ("1.21", 21),
            ("1.21.11", 21),
            ("26.1", 25),
            ("26.3", 25),
        ] {
            let parsed = GameVersion::parse(version).unwrap();

            assert_eq!(parsed.java_major(), java, "{version}");
            assert_eq!(parsed.to_string(), version);
        }
    }

    #[test]
    fn newer_releases_compare_as_newer() {
        let version = |text| GameVersion::parse(text).unwrap();

        assert!(version("1.21") < version("1.21.1"));
        assert!(version("1.19.4") < version("1.21"));
        assert!(version("1.21.11") < version("26.1"));
    }
}
