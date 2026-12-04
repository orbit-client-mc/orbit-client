//! The two strings `CreateProcessW` takes that `std::process::Command` normally builds: the command
//! line, quoted the way the C runtime splits it back, and the environment block.

use std::ffi::{OsStr, OsString};
use std::os::windows::ffi::OsStrExt;

/// The program followed by its arguments, each quoted only where it has to be, ending in a NUL.
/// Only for programs that split their command line as the C runtime does, which `java.exe` does.
pub fn command_line(program: &OsStr, args: &[String]) -> Vec<u16> {
    let mut line: Vec<u16> = Vec::new();
    // The program is always quoted: its path is not split by the runtime's rules but by the
    // loader's, and a quoted path with spaces is read whole by both.
    line.push(u16::from(b'"'));
    line.extend(program.encode_wide());
    line.push(u16::from(b'"'));
    for arg in args {
        line.push(u16::from(b' '));
        push_quoted(&mut line, arg);
    }
    line.push(0);
    line
}

fn push_quoted(line: &mut Vec<u16>, arg: &str) {
    let needs_quotes = arg.is_empty() || arg.contains([' ', '\t', '\n', '\x0b', '"']);
    if !needs_quotes {
        line.extend(arg.encode_utf16());
        return;
    }
    line.push(u16::from(b'"'));
    let mut backslashes = 0usize;
    for unit in arg.encode_utf16() {
        if unit == u16::from(b'\\') {
            backslashes += 1;
        } else {
            if unit == u16::from(b'"') {
                // Each backslash before a quote is doubled, and the quote itself escaped.
                line.extend(std::iter::repeat_n(u16::from(b'\\'), backslashes + 1));
            }
            backslashes = 0;
        }
        line.push(unit);
    }
    // Backslashes before the closing quote are doubled so they do not escape it.
    line.extend(std::iter::repeat_n(u16::from(b'\\'), backslashes));
    line.push(u16::from(b'"'));
}

/// The variables the game is given: what Windows, its drivers and Java look up. Anything else the
/// launcher has, such as a token a developer keeps in a variable, stays out of the container.
pub const GAME_ENVIRONMENT: &[&str] = &[
    "ALLUSERSPROFILE",
    "APPDATA",
    "COMMONPROGRAMFILES",
    "COMMONPROGRAMFILES(X86)",
    "COMMONPROGRAMW6432",
    "COMPUTERNAME",
    "COMSPEC",
    "DRIVERDATA",
    "HOMEDRIVE",
    "HOMEPATH",
    "LOCALAPPDATA",
    "NUMBER_OF_PROCESSORS",
    "OS",
    "PATH",
    "PATHEXT",
    "PROCESSOR_ARCHITECTURE",
    "PROCESSOR_IDENTIFIER",
    "PROCESSOR_LEVEL",
    "PROCESSOR_REVISION",
    "PROGRAMDATA",
    "PROGRAMFILES",
    "PROGRAMFILES(X86)",
    "PROGRAMW6432",
    "PUBLIC",
    "SYSTEMDRIVE",
    "SYSTEMROOT",
    "TEMP",
    "TMP",
    "USERDOMAIN",
    "USERNAME",
    "USERPROFILE",
    "WINDIR",
];

/// `NAME=value` entries, each ending in a NUL, sorted by name as Windows expects, and a final NUL.
/// Only the `allowed` names of `vars` are kept, less the `removed` ones; names compare without case.
pub fn environment_block(
    vars: impl IntoIterator<Item = (OsString, OsString)>,
    allowed: &[&str],
    removed: &[&str],
) -> Vec<u16> {
    let key = |name: &OsStr| name.to_string_lossy().to_uppercase();
    let listed = |list: &[&str], name: &str| list.iter().any(|n| n.to_uppercase() == name);
    let mut entries: Vec<(OsString, OsString)> = vars
        .into_iter()
        .filter(|(name, _)| {
            let name = key(name);
            listed(allowed, &name) && !listed(removed, &name)
        })
        .collect();
    entries.sort_by_cached_key(|(name, _)| key(name));

    let mut block = Vec::new();
    for (name, value) in &entries {
        block.extend(name.encode_wide());
        block.push(u16::from(b'='));
        block.extend(value.encode_wide());
        block.push(0);
    }
    if entries.is_empty() {
        block.push(0);
    }
    block.push(0);
    block
}

#[cfg(test)]
mod tests {
    use super::*;

    fn text(units: &[u16]) -> String {
        String::from_utf16(units).expect("utf-16")
    }

    fn line(args: &[&str]) -> String {
        let args: Vec<String> = args.iter().map(|a| (*a).to_owned()).collect();
        let units = command_line(OsStr::new("C:\\Program Files\\Java\\bin\\java.exe"), &args);
        assert_eq!(units.last(), Some(&0));
        text(&units[..units.len() - 1])
    }

    #[test]
    fn plain_arguments_are_left_as_they_are() {
        assert_eq!(
            line(&["-Xmx4G", "-cp", "a.jar;b.jar"]),
            r#""C:\Program Files\Java\bin\java.exe" -Xmx4G -cp a.jar;b.jar"#
        );
    }

    #[test]
    fn arguments_with_spaces_or_quotes_are_quoted_so_they_split_back_the_same() {
        let cases = [
            ("C:\\Users\\a b\\x", r#""C:\Users\a b\x""#),
            ("", r#""""#),
            (r#"say "hi""#, r#""say \"hi\"""#),
            // A trailing backslash would otherwise escape the closing quote.
            ("C:\\a b\\", r#""C:\a b\\""#),
            (r#"a\"b c"#, r#""a\\\"b c""#),
        ];
        for (arg, quoted) in cases {
            assert_eq!(
                line(&[arg]),
                format!(r#""C:\Program Files\Java\bin\java.exe" {quoted}"#),
                "{arg}"
            );
        }
    }

    fn entries(block: &[u16]) -> Vec<String> {
        assert!(block.ends_with(&[0, 0]), "block ends with two NULs");
        text(&block[..block.len() - 2])
            .split('\0')
            .map(str::to_owned)
            .collect()
    }

    fn os(pairs: &[(&str, &str)]) -> Vec<(OsString, OsString)> {
        pairs
            .iter()
            .map(|(n, v)| (OsString::from(n), OsString::from(v)))
            .collect()
    }

    #[test]
    fn only_allowed_variables_are_kept_whatever_their_case_and_sorted() {
        let block = environment_block(
            os(&[
                ("windir", "C:\\Windows"),
                ("GITHUB_TOKEN", "ghp_secret"),
                ("Path", "C:\\x"),
                ("APPDATA", "C:\\a"),
            ]),
            GAME_ENVIRONMENT,
            &[],
        );

        assert_eq!(
            entries(&block),
            ["APPDATA=C:\\a", "Path=C:\\x", "windir=C:\\Windows"]
        );
    }

    #[test]
    fn removed_variables_are_gone_even_when_allowed() {
        let block = environment_block(
            os(&[
                ("Path", "C:\\x"),
                ("java_tool_options", "-javaagent:evil.jar"),
            ]),
            &["PATH", "JAVA_TOOL_OPTIONS"],
            &["JAVA_TOOL_OPTIONS"],
        );

        assert_eq!(entries(&block), ["Path=C:\\x"]);
    }

    #[test]
    fn the_game_is_not_given_the_java_option_variables() {
        for name in [
            "JAVA_TOOL_OPTIONS",
            "_JAVA_OPTIONS",
            "JDK_JAVA_OPTIONS",
            "JAVA_OPTIONS",
        ] {
            assert!(!GAME_ENVIRONMENT.contains(&name), "{name}");
        }
    }
}
