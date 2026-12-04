//! Opening a link from a project's description. The text is an author's, and what opens it in
//! Windows takes anything that resolves to a local path as a file or a folder, so what is opened is
//! never the author's text: it is an address rebuilt here, from characters that mean nothing else.

use reqwest::Url;

const SITE: &str = "https://modrinth.com";
const MAX_LINK_LEN: usize = 2048;

/// The address to open for `link`; `None` when it is not a page of `https://modrinth.com/`. The
/// query and the fragment are left out: the parser does not resolve `..` inside them.
pub fn page_url(link: &str) -> Option<String> {
    if link.len() > MAX_LINK_LEN {
        return None;
    }
    let url = Url::parse(link).ok()?;
    let is_the_site = url.scheme() == "https"
        && url.host_str() == Some("modrinth.com")
        && url.port().is_none()
        && url.username().is_empty()
        && url.password().is_none();
    let path = url.path();
    (is_the_site && path.split('/').all(is_plain_segment)).then(|| format!("{SITE}{path}"))
}

/// What a Modrinth address is made of. No `%`, `:` or `\`, and no dot at either end of a segment,
/// which Windows would trim into another path.
fn is_plain_segment(segment: &str) -> bool {
    !segment.starts_with('.')
        && !segment.ends_with('.')
        && segment
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || b"_-+.".contains(&byte))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn keeps_the_pages_authors_link_to() {
        for link in [
            "https://modrinth.com/",
            "https://modrinth.com/mod/sodium",
            "https://modrinth.com/mod/fabric-api/versions",
            "https://modrinth.com/project/AANobbMI",
            "https://modrinth.com/user/some_one.else+x",
        ] {
            assert_eq!(page_url(link).as_deref(), Some(link), "{link}");
        }
    }

    #[test]
    fn drops_the_query_and_the_fragment() {
        let up = "../".repeat(30);
        for link in [
            "https://modrinth.com/mod/sodium?version=1".to_owned(),
            "https://modrinth.com/mod/sodium#features".to_owned(),
            format!("https://modrinth.com/mod/sodium#/{up}Windows/System32"),
            format!("https://modrinth.com/mod/sodium?x=/{up}Windows/System32/calc.exe"),
        ] {
            assert_eq!(
                page_url(&link).as_deref(),
                Some("https://modrinth.com/mod/sodium"),
                "{link}"
            );
        }
    }

    #[test]
    fn never_returns_something_that_climbs_to_a_local_path() {
        let up = "../".repeat(30);
        let back = "..\\".repeat(30);
        let encoded = "%2e%2e/".repeat(30);
        for link in [
            format!("https://modrinth.com/{up}Windows/System32"),
            format!("https://modrinth.com\\{back}Windows"),
            format!("https://modrinth.com/{encoded}Windows"),
            format!("https://modrinth.com/#/{up}Users"),
        ] {
            // The parser resolves these inside the site: what is left is a harmless web address.
            if let Some(page) = page_url(&link) {
                assert!(page.starts_with("https://modrinth.com/"), "{page}");
                assert!(!page.contains(".."), "{page}");
                assert!(!page.contains(['\\', '%', '?', '#']), "{page}");
            }
        }
    }

    #[test]
    fn refuses_what_is_not_a_plain_page_of_the_site() {
        for link in [
            "http://modrinth.com/mod/sodium",
            "https://modrinth.com.evil.example/x",
            "https://evil.example/https://modrinth.com/",
            "https://modrinth.com:8443/x",
            "https://user:secret@modrinth.com/x",
            "https://cdn.modrinth.com/data/x.exe",
            "file:///C:/Windows",
            "C:\\Windows",
            "/mod/sodium",
            "",
            // Windows trims trailing dots, and encoded or odd characters have no business here.
            "https://modrinth.com/.../x",
            "https://modrinth.com/x./y",
            "https://modrinth.com/.hidden",
            "https://modrinth.com/..%2f..%2fWindows",
            "https://modrinth.com/a b",
            "https://modrinth.com/\" --x=\"y",
            "https://modrinth.com/C:/Windows",
        ] {
            assert_eq!(page_url(link), None, "{link}");
        }
        let long = format!("https://modrinth.com/{}", "a".repeat(3000));
        assert_eq!(page_url(&long), None);
    }
}
