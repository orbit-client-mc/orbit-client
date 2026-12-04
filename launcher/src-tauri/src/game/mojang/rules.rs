//! The `rules` Mojang puts on libraries and arguments: no rules means "always"; otherwise the last
//! rule that matches decides, and nothing matching means "no".

use std::collections::BTreeMap;

use serde::Deserialize;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Action {
    Allow,
    Disallow,
}

#[derive(Debug, Clone, Deserialize)]
pub struct OsRule {
    pub name: Option<String>,
    pub arch: Option<String>,
    pub version: Option<String>,
    #[serde(rename = "versionRange")]
    pub version_range: Option<serde_json::Value>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct Rule {
    pub action: Action,
    pub os: Option<OsRule>,
    pub features: Option<BTreeMap<String, bool>>,
}

/// The system the game is installed for, in Mojang's names (`windows`, `x86_64`).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Platform {
    pub os: &'static str,
    pub arch: &'static str,
}

impl Platform {
    pub fn current() -> Self {
        Self {
            os: match std::env::consts::OS {
                "macos" => "osx",
                other => other,
            },
            arch: std::env::consts::ARCH,
        }
    }
}

impl Platform {
    /// What Mojang writes for `${arch}` in the name of a jar of native libraries.
    pub(crate) fn bits(self) -> &'static str {
        match self.arch {
            "x86" | "arm" => "32",
            _ => "64",
        }
    }
}

impl Rule {
    /// The launcher turns no optional feature on (demo, custom resolution, quick play). A rule that
    /// depends on the system's version never matches: the launcher does not read that version.
    fn matches(&self, platform: Platform) -> bool {
        let features = self
            .features
            .as_ref()
            .is_none_or(|features| features.values().all(|wanted| !wanted));
        let os = self.os.as_ref().is_none_or(|os| {
            os.name.as_deref().is_none_or(|name| name == platform.os)
                && os.arch.as_deref().is_none_or(|arch| arch == platform.arch)
                && os.version.is_none()
                && os.version_range.is_none()
        });
        features && os
    }
}

pub fn allows(rules: &[Rule], platform: Platform) -> bool {
    if rules.is_empty() {
        return true;
    }
    rules
        .iter()
        .rev()
        .find(|rule| rule.matches(platform))
        .is_some_and(|rule| rule.action == Action::Allow)
}

#[cfg(test)]
mod tests {
    use super::*;

    const WINDOWS: Platform = Platform {
        os: "windows",
        arch: "x86_64",
    };

    fn rules(json: &str) -> Vec<Rule> {
        serde_json::from_str(json).unwrap()
    }

    #[test]
    fn no_rules_means_always() {
        assert!(allows(&[], WINDOWS));
    }

    #[test]
    fn a_rule_for_another_system_excludes_the_entry() {
        let osx = rules(r#"[{"action":"allow","os":{"name":"osx"}}]"#);
        let windows = rules(r#"[{"action":"allow","os":{"name":"windows"}}]"#);

        assert!(!allows(&osx, WINDOWS));
        assert!(allows(&windows, WINDOWS));
    }

    #[test]
    fn the_last_matching_rule_decides() {
        let all_but_windows =
            rules(r#"[{"action":"allow"},{"action":"disallow","os":{"name":"windows"}}]"#);

        assert!(!allows(&all_but_windows, WINDOWS));
    }

    #[test]
    fn optional_features_architectures_and_system_versions_do_not_match() {
        for json in [
            r#"[{"action":"allow","features":{"is_demo_user":true}}]"#,
            r#"[{"action":"allow","os":{"arch":"x86"}}]"#,
            r#"[{"action":"allow","os":{"name":"windows","versionRange":{"min":"10"}}}]"#,
        ] {
            assert!(!allows(&rules(json), WINDOWS), "{json}");
        }
    }
}
