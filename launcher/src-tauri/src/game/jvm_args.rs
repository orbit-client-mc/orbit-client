//! The JVM arguments of a launch.
//!
//! The webview sends structured settings plus the text the player typed in the "extra arguments" box.
//! This module validates that text and builds the argument list itself, so the UI never supplies
//! argv. Each token is rejected by *code* (the UI owns the wording), and the rules are shared with the
//! editor through `fixtures/jvm-extra-args.json`, which both test suites run.
//!
//! The webview is the untrusted side, so an option that runs a command (`-XX:OnError`), swaps the
//! classpath or main class, loads an agent, writes the command line (with the access token) to a
//! file or turns on the game's own login would turn a compromised page into code execution or a
//! stolen session. Refusing the options known to be dangerous is an arms race the JVM always wins,
//! so the rule is the other way round: only plain ASCII, and only the option shapes in
//! [`is_allowed`] (memory, collector tuning, a few properties) get through. The specific refusals
//! that run first exist so the player is told *why*, not because they are the protection.
//!
//! Plain ASCII matters on Windows: `java.exe` reads its command line through the ANSI code page,
//! which maps lookalikes (fullwidth letters, U+FF02) onto ASCII letters and quotes *after* this
//! module has validated the text.

use serde::{Deserialize, Serialize};
use thiserror::Error;

pub const MIN_MEMORY_GB: u32 = 1;
pub const MAX_MEMORY_GB: u32 = 64;
/// Far more than any real set of options needs; stops a pasted file from becoming an argv.
pub const MAX_EXTRA_ARGS_CHARS: usize = 4096;

const REQUIRED_EXPORT: &str = "--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED";
const ALWAYS_PRE_TOUCH: &str = "-XX:+AlwaysPreTouch";
const DISABLE_EXPLICIT_GC: &str = "-XX:+DisableExplicitGC";
const BIG_CODE_CACHE: &str = "-XX:ReservedCodeCacheSize=512m";
const ZGC_FLAG: &str = "-XX:+UseZGC";
const ZGC_ARGS: &[&str] = &[ZGC_FLAG, "-XX:+ZGenerational"];
const LENIENT_FLAG: &str = "-XX:+IgnoreUnrecognizedVMOptions";
/// Before 15, ZGC is experimental or does not exist.
const ZGC_SINCE: u32 = 15;
const GENERATIONAL_SWITCH_ADDED_IN: u32 = 21;
/// `--add-opens` and the like came with the module system.
const MODULES_SINCE: u32 = 9;
/// The newest Java the saved options are written for.
const OPTIONS_WRITTEN_FOR: u32 = 25;
/// From Java 24 on, ZGC is always generational and the switch no longer exists.
const GENERATIONAL_SWITCH_REMOVED_IN: u32 = 24;
// 4 MiB regions keep chunk packets (up to ~2 MiB) out of the humongous path.
const G1_ARGS: &[&str] = &[
    "-XX:+UseG1GC",
    "-XX:MaxGCPauseMillis=15",
    "-XX:G1HeapRegionSize=4M",
    "-XX:+ParallelRefProcEnabled",
];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum GcPreset {
    Zgc,
    G1,
    Default,
}

impl GcPreset {
    fn args(self) -> &'static [&'static str] {
        match self {
            Self::Zgc => ZGC_ARGS,
            Self::G1 => G1_ARGS,
            Self::Default => &[],
        }
    }

    /// The flag that selects the collector, when the preset selects one.
    fn collector_flag(self) -> Option<&'static str> {
        self.args().first().copied()
    }
}

/// Everything the player can change about how the JVM starts. Mirrors `JvmSettings` in the UI.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct JvmSettings {
    pub memory_gb: u32,
    pub gc: GcPreset,
    pub always_pre_touch: bool,
    pub disable_explicit_gc: bool,
    pub big_code_cache: bool,
    pub extra_args: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum IssueCode {
    UnterminatedQuote,
    NotAnOption,
    Classpath,
    Modules,
    Agent,
    Execution,
    GameLogin,
    Property,
    CollectorConflict,
    ControlChar,
    /// Anything outside printable ASCII; Windows would map it to something else before Java reads it.
    NonAscii,
    /// `-Pname=value`: a Gradle property, not a JVM option.
    GradleProperty,
    /// A well-formed option that is not on the list the launcher passes through.
    NotAllowed,
    TooLong,
    /// A warning: the heap is controlled by the memory setting, and this one would win.
    HeapSize,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Severity {
    Error,
    Warning,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ArgIssue {
    pub severity: Severity,
    /// The argument the issue is about; `None` for problems with the text as a whole.
    pub arg: Option<String>,
    pub code: IssueCode,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ParsedExtraArgs {
    pub args: Vec<String>,
    pub issues: Vec<ArgIssue>,
}

impl ParsedExtraArgs {
    pub fn first_error(&self) -> Option<&ArgIssue> {
        self.issues
            .iter()
            .find(|issue| issue.severity == Severity::Error)
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Error, Serialize)]
#[serde(tag = "kind", rename_all = "camelCase")]
pub enum JvmArgsError {
    #[error("the memory must be between {MIN_MEMORY_GB} and {MAX_MEMORY_GB} GB (got {gb})")]
    MemoryOutOfRange { gb: u32 },
    #[error("the extra argument {arg:?} is not allowed ({code:?})")]
    Rejected {
        arg: Option<String>,
        code: IssueCode,
    },
}

/// Fits the options to the Java that will run them. The saved settings are one set for every
/// version, so this runs on the composed list: an option an older Java lacks must not keep the
/// game from starting.
pub fn fit_to_java(args: Vec<String>, major: u32) -> Vec<String> {
    let has_generational_switch =
        (GENERATIONAL_SWITCH_ADDED_IN..GENERATIONAL_SWITCH_REMOVED_IN).contains(&major);
    let mut fitted = Vec::with_capacity(args.len() + G1_ARGS.len());
    if major < OPTIONS_WRITTEN_FOR {
        // First, so that it covers every `-XX` option after it.
        fitted.push(LENIENT_FLAG.to_owned());
    }
    for arg in args {
        let is_lacking = (arg.ends_with("ZGenerational") && !has_generational_switch)
            || (arg.starts_with("--add-") && major < MODULES_SINCE);
        if is_lacking {
            continue;
        }
        if arg == ZGC_FLAG && major < ZGC_SINCE {
            fitted.extend(G1_ARGS.iter().map(|flag| (*flag).to_owned()));
            continue;
        }
        fitted.push(arg);
    }
    fitted
}

/// Splits the text into arguments the way the editor does: whitespace separates them, double quotes
/// keep spaces together (and are dropped), and every line is tokenized on its own, so a quote never
/// spans a line break. Returns whether a quote was left open.
fn tokenize(text: &str) -> (Vec<String>, bool) {
    let mut tokens = Vec::new();
    let mut unterminated = false;
    for line in text.replace("\r\n", "\n").split(['\n', '\r']) {
        let (line_tokens, open) = tokenize_line(line);
        tokens.extend(line_tokens);
        unterminated |= open;
    }
    (tokens, unterminated)
}

/// JavaScript's `\s`, which the editor uses: Rust's `White_Space` minus U+0085, plus the byte order
/// mark. U+0085 stays inside the token and is then refused as a control character.
fn is_separator(c: char) -> bool {
    (c.is_whitespace() && c != '\u{85}') || c == '\u{feff}'
}

fn tokenize_line(line: &str) -> (Vec<String>, bool) {
    let mut tokens = Vec::new();
    let mut current = String::new();
    let mut started = false;
    let mut in_quotes = false;
    for c in line.chars() {
        if c == '"' {
            in_quotes = !in_quotes;
            started = true;
        } else if !in_quotes && is_separator(c) {
            if started {
                tokens.push(std::mem::take(&mut current));
            }
            started = false;
        } else {
            current.push(c);
            started = true;
        }
    }
    if started {
        tokens.push(current);
    }
    (tokens, in_quotes)
}

pub fn parse_extra_args(text: &str, gc: GcPreset) -> ParsedExtraArgs {
    if text.chars().count() > MAX_EXTRA_ARGS_CHARS {
        return ParsedExtraArgs {
            args: Vec::new(),
            issues: vec![ArgIssue {
                severity: Severity::Error,
                arg: None,
                code: IssueCode::TooLong,
            }],
        };
    }
    let (args, unterminated) = tokenize(text);
    let mut issues = Vec::new();
    if unterminated {
        issues.push(ArgIssue {
            severity: Severity::Error,
            arg: None,
            code: IssueCode::UnterminatedQuote,
        });
    }
    for arg in &args {
        if let Some((severity, code)) = issue_for(arg, gc) {
            issues.push(ArgIssue {
                severity,
                arg: Some(arg.clone()),
                code,
            });
        }
    }
    ParsedExtraArgs { args, issues }
}

fn issue_for(arg: &str, gc: GcPreset) -> Option<(Severity, IssueCode)> {
    use IssueCode::*;
    let error = |code| Some((Severity::Error, code));
    if arg.chars().any(char::is_control) {
        return error(ControlChar);
    }
    if !arg.is_ascii() {
        return error(NonAscii);
    }
    if !arg.starts_with('-') {
        return error(NotAnOption);
    }
    if arg.starts_with("-P") {
        return error(GradleProperty);
    }
    if is_classpath_option(arg) {
        return error(Classpath);
    }
    if is_module_option(arg) {
        return error(Modules);
    }
    if is_agent_option(arg) {
        return error(Agent);
    }
    if let Some(rest) = arg.strip_prefix("-XX:")
        && is_execution_flag(rest)
    {
        return error(Execution);
    }
    if let Some(rest) = arg.strip_prefix("-D")
        && let Some(code) = property_issue(rest)
    {
        return error(code);
    }
    if !is_allowed(arg) {
        return error(NotAllowed);
    }
    if is_heap_option(arg) {
        return Some((Severity::Warning, HeapSize));
    }
    if is_collector_option(arg) && gc.collector_flag().is_some_and(|flag| flag != arg) {
        return error(CollectorConflict);
    }
    None
}

/// `--name` or `--name=value`.
fn is_long_option(arg: &str, name: &str) -> bool {
    arg.strip_prefix(name)
        .is_some_and(|rest| rest.is_empty() || rest.starts_with('='))
}

fn is_classpath_option(arg: &str) -> bool {
    matches!(arg, "-cp" | "-classpath" | "-jar")
        || is_long_option(arg, "--class-path")
        || arg.starts_with("-Xbootclasspath")
}

fn is_module_option(arg: &str) -> bool {
    matches!(arg, "-p" | "-m")
        || [
            "--module-path",
            "--module",
            "--add-modules",
            "--patch-module",
            "--upgrade-module-path",
        ]
        .iter()
        .any(|name| is_long_option(arg, name))
}

fn is_agent_option(arg: &str) -> bool {
    ["-javaagent", "-agentlib:", "-agentpath:", "-Xrun"]
        .iter()
        .any(|prefix| arg.starts_with(prefix))
        || matches!(arg, "-Xdebug" | "-Xnoagent")
}

/// `rest` is what follows `-XX:`, for example `+UnlockDiagnosticVMOptions` or `OnError=calc`.
fn is_execution_flag(rest: &str) -> bool {
    let name = rest.trim_start_matches(['+', '-']);
    let name = name.split('=').next().unwrap_or(name);
    matches!(
        name,
        "OnError"
            | "OnOutOfMemoryError"
            | "VMOptionsFile"
            | "Flags"
            | "UnlockDiagnosticVMOptions"
            | "SharedArchiveFile"
            | "ArchiveClassesAtExit"
    )
}

/// System properties that change what code runs or where it comes from. `rest` follows `-D`.
fn property_issue(rest: &str) -> Option<IssueCode> {
    const EXACT: &[&str] = &[
        "java.library.path",
        "java.ext.dirs",
        "java.endorsed.dirs",
        "user.dir",
        "log4j.configurationFile",
        "log4j2.configurationFile",
        "log4j.configurationFactory",
        "log4j2.configurationFactory",
    ];
    const PREFIXES: &[&str] = &[
        "pvpclient.",
        "fabric.",
        "com.sun.management.",
        "java.security.",
        "jdk.",
        "sun.boot.",
        "org.lwjgl.",
    ];
    let key = rest.split_once('=').map_or(rest, |(key, _)| key);
    if key.starts_with("pvpclient.msaClientId") {
        return Some(IssueCode::GameLogin);
    }
    if ALLOWED_PROPERTIES.contains(&key) {
        return None;
    }
    if matches!(key, "java.class.path" | "java.system.class.loader") {
        return Some(IssueCode::Classpath);
    }
    (EXACT.contains(&key) || PREFIXES.iter().any(|prefix| key.starts_with(prefix)))
        .then_some(IssueCode::Property)
}

/// `-XX:` switches that are safe to flip: memory and collector tuning, nothing that writes files,
/// runs commands or reaches the network.
const BOOL_FLAGS: &[&str] = &[
    "AlwaysPreTouch",
    "DisableExplicitGC",
    "ParallelRefProcEnabled",
    "UseStringDeduplication",
    "UseCompressedOops",
    "UseTransparentHugePages",
    "UseLargePages",
    "UseNUMA",
    "ZGenerational",
    "UnlockExperimentalVMOptions",
];
const COLLECTOR_FLAGS: &[&str] = &[
    "UseSerialGC",
    "UseParallelGC",
    "UseG1GC",
    "UseZGC",
    "UseShenandoahGC",
];
/// `-XX:Name=<number or size>`. The heap ones only warn: the memory setting is what controls them.
const VALUE_FLAGS: &[&str] = &[
    "MaxGCPauseMillis",
    "G1HeapRegionSize",
    "G1NewSizePercent",
    "G1MaxNewSizePercent",
    "G1ReservePercent",
    "G1HeapWastePercent",
    "G1MixedGCCountTarget",
    "InitiatingHeapOccupancyPercent",
    "ParallelGCThreads",
    "ConcGCThreads",
    "ReservedCodeCacheSize",
    "MetaspaceSize",
    "MaxMetaspaceSize",
    "SoftMaxHeapSize",
    "ZCollectionInterval",
    "ZAllocationSpikeTolerance",
    "InitialHeapSize",
    "MaxHeapSize",
    "MinRAMPercentage",
    "MaxRAMPercentage",
    "InitialRAMPercentage",
];
/// The only `-D` keys that pass. The two `pvpclient.` ones are the shader pack switches that
/// `gradlew runClient` turns `-Pshaderpack` and `-Pgputimers` into.
const ALLOWED_PROPERTIES: &[&str] = &[
    "file.encoding",
    "user.language",
    "user.country",
    "pvpclient.shaderpack",
    "pvpclient.gputimers",
];
const SHADER_PACK_NAME_CHARS: &str = "._ ()[]+-";
const MAX_SHADER_PACK_NAME: usize = 100;

/// The option shapes the launcher passes through. Everything else is refused.
fn is_allowed(arg: &str) -> bool {
    if let Some(size) = ["-Xss", "-Xmn", "-Xms", "-Xmx"]
        .iter()
        .find_map(|prefix| arg.strip_prefix(prefix))
    {
        return is_quantity(size);
    }
    if let Some(rest) = arg.strip_prefix("-XX:") {
        return is_allowed_xx(rest);
    }
    if let Some(rest) = arg.strip_prefix("-D") {
        return is_allowed_property(rest);
    }
    is_allowed_module_access(arg)
}

/// `rest` follows `-XX:`.
fn is_allowed_xx(rest: &str) -> bool {
    if let Some(name) = rest.strip_prefix('+') {
        return BOOL_FLAGS.contains(&name) || COLLECTOR_FLAGS.contains(&name);
    }
    if let Some(name) = rest.strip_prefix('-') {
        return BOOL_FLAGS.contains(&name);
    }
    rest.split_once('=')
        .is_some_and(|(name, value)| VALUE_FLAGS.contains(&name) && is_quantity(value))
}

/// `rest` follows `-D`: a listed key with a value of the shape that key takes.
fn is_allowed_property(rest: &str) -> bool {
    let Some((key, value)) = rest.split_once('=') else {
        return false;
    };
    match key {
        "file.encoding" | "user.language" | "user.country" => is_plain(value, "._-", 32),
        "pvpclient.shaderpack" => is_plain(value, SHADER_PACK_NAME_CHARS, MAX_SHADER_PACK_NAME),
        "pvpclient.gputimers" => matches!(value, "true" | "false"),
        _ => false,
    }
}

/// `--add-opens=module/package=ALL-UNNAMED` and `--add-exports=...`, which the game's own run uses.
fn is_allowed_module_access(arg: &str) -> bool {
    let Some(rest) = arg
        .strip_prefix("--add-opens=")
        .or_else(|| arg.strip_prefix("--add-exports="))
    else {
        return false;
    };
    rest.strip_suffix("=ALL-UNNAMED")
        .and_then(|target| target.split_once('/'))
        .is_some_and(|(module, package)| is_plain(module, "._", 64) && is_plain(package, "._", 128))
}

/// A non-empty run of ASCII letters and digits plus `extra`, at most `max` long.
fn is_plain(value: &str, extra: &str, max: usize) -> bool {
    !value.is_empty()
        && value.len() <= max
        && value
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || extra.contains(c))
}

/// `512`, `3G`, `512k`, `0.5`: digits, an optional fraction and an optional unit.
fn is_quantity(value: &str) -> bool {
    let number = value
        .strip_suffix(['k', 'K', 'm', 'M', 'g', 'G'])
        .unwrap_or(value);
    let (whole, fraction) = match number.split_once('.') {
        Some((whole, fraction)) => (whole, Some(fraction)),
        None => (number, None),
    };
    let digits = |text: &str| !text.is_empty() && text.bytes().all(|byte| byte.is_ascii_digit());
    digits(whole) && fraction.is_none_or(digits)
}

fn is_heap_option(arg: &str) -> bool {
    [
        "-Xms",
        "-Xmx",
        "-XX:InitialHeapSize=",
        "-XX:MaxHeapSize=",
        "-XX:MinRAMPercentage=",
        "-XX:MaxRAMPercentage=",
        "-XX:InitialRAMPercentage=",
    ]
    .iter()
    .any(|prefix| arg.starts_with(prefix))
}

/// `-XX:+Use<word>GC`, the shape of every collector switch.
fn is_collector_option(arg: &str) -> bool {
    arg.strip_prefix("-XX:+Use")
        .and_then(|rest| rest.strip_suffix("GC"))
        .is_some_and(|word| word.chars().all(|c| c.is_ascii_alphanumeric() || c == '_'))
}

/// The arguments for the profile, in the order the dev run uses: the required export, a fixed heap,
/// the tuning flags, the collector, then the player's own. Fails closed on the first rejected argument.
pub fn compose(settings: &JvmSettings) -> Result<Vec<String>, JvmArgsError> {
    if !(MIN_MEMORY_GB..=MAX_MEMORY_GB).contains(&settings.memory_gb) {
        return Err(JvmArgsError::MemoryOutOfRange {
            gb: settings.memory_gb,
        });
    }
    let extra = parse_extra_args(&settings.extra_args, settings.gc);
    if let Some(issue) = extra.first_error() {
        return Err(JvmArgsError::Rejected {
            arg: issue.arg.clone(),
            code: issue.code,
        });
    }
    let mut args = vec![
        REQUIRED_EXPORT.to_owned(),
        format!("-Xms{}G", settings.memory_gb),
        format!("-Xmx{}G", settings.memory_gb),
    ];
    let tuning = [
        (settings.always_pre_touch, ALWAYS_PRE_TOUCH),
        (settings.disable_explicit_gc, DISABLE_EXPLICIT_GC),
        (settings.big_code_cache, BIG_CODE_CACHE),
    ];
    args.extend(
        tuning
            .into_iter()
            .filter(|(enabled, _)| *enabled)
            .map(|(_, flag)| flag.to_owned()),
    );
    args.extend(settings.gc.args().iter().map(|arg| (*arg).to_owned()));
    args.extend(extra.args);
    Ok(args)
}

#[cfg(test)]
mod tests {
    use super::*;

    const FIXTURE: &str = include_str!("../../../fixtures/jvm-extra-args.json");

    fn composed(gc: GcPreset) -> Vec<String> {
        compose(&JvmSettings {
            memory_gb: 2,
            gc,
            always_pre_touch: true,
            disable_explicit_gc: true,
            big_code_cache: true,
            extra_args: "--add-opens=java.base/java.lang=ALL-UNNAMED".to_owned(),
        })
        .unwrap()
    }

    fn has(args: &[String], wanted: &str) -> bool {
        args.iter().any(|arg| arg == wanted)
    }

    #[test]
    fn java_8_gets_g1_and_none_of_what_would_stop_it_from_starting() {
        let args = fit_to_java(composed(GcPreset::Zgc), 8);

        assert_eq!(args[0], "-XX:+IgnoreUnrecognizedVMOptions");
        for flag in G1_ARGS {
            assert!(has(&args, flag), "{flag} in {args:?}");
        }
        assert!(!args.iter().any(|arg| arg.contains("ZGC")), "{args:?}");
        assert!(
            !args.iter().any(|arg| arg.contains("ZGenerational")),
            "{args:?}"
        );
        assert!(!args.iter().any(|arg| arg.starts_with("--")), "{args:?}");
        assert!(has(&args, "-Xmx2G"));
    }

    #[test]
    fn zgc_stays_from_java_15_and_generational_only_where_the_switch_exists() {
        for (major, is_zgc, is_generational, is_lenient) in [
            (11, false, false, true),
            (17, true, false, true),
            (21, true, true, true),
            (23, true, true, true),
            (24, true, false, true),
            (25, true, false, false),
            (26, true, false, false),
        ] {
            let args = fit_to_java(composed(GcPreset::Zgc), major);

            assert_eq!(has(&args, "-XX:+UseZGC"), is_zgc, "{major}: {args:?}");
            assert_eq!(has(&args, "-XX:+UseG1GC"), !is_zgc, "{major}: {args:?}");
            assert_eq!(has(&args, "-XX:+ZGenerational"), is_generational, "{major}");
            assert_eq!(
                has(&args, "-XX:+IgnoreUnrecognizedVMOptions"),
                is_lenient,
                "{major}"
            );
            assert!(has(&args, "--add-opens=java.base/java.lang=ALL-UNNAMED"));
        }
    }

    #[test]
    fn the_other_collectors_are_left_alone() {
        let g1 = fit_to_java(composed(GcPreset::G1), 8);
        let default = fit_to_java(composed(GcPreset::Default), 8);

        assert_eq!(g1.iter().filter(|arg| *arg == "-XX:+UseG1GC").count(), 1);
        assert!(
            !default
                .iter()
                .any(|arg| arg.ends_with("GC") && arg.contains("+Use"))
        );
    }

    fn settings(extra_args: &str) -> JvmSettings {
        JvmSettings {
            memory_gb: 3,
            gc: GcPreset::Zgc,
            always_pre_touch: true,
            disable_explicit_gc: true,
            big_code_cache: true,
            extra_args: extra_args.to_owned(),
        }
    }

    fn code_name(code: IssueCode) -> String {
        serde_json::to_value(code)
            .unwrap()
            .as_str()
            .unwrap()
            .to_owned()
    }

    #[test]
    fn follows_the_shared_fixture_exactly() {
        let fixture: serde_json::Value = serde_json::from_str(FIXTURE).unwrap();
        let cases = fixture["cases"].as_array().unwrap();
        assert!(cases.len() > 40, "the fixture lost cases");
        for case in cases {
            let name = case["name"].as_str().unwrap();
            let gc: GcPreset = serde_json::from_value(case["gc"].clone()).unwrap();
            let parsed = parse_extra_args(case["input"].as_str().unwrap(), gc);

            let expected_args: Vec<&str> = case["args"]
                .as_array()
                .unwrap()
                .iter()
                .map(|v| v.as_str().unwrap())
                .collect();
            assert_eq!(parsed.args, expected_args, "args of {name:?}");

            let expected_errors: Vec<(Option<String>, String)> = case["errors"]
                .as_array()
                .unwrap()
                .iter()
                .map(|e| {
                    (
                        e["arg"].as_str().map(str::to_owned),
                        e["code"].as_str().unwrap().to_owned(),
                    )
                })
                .collect();
            let errors: Vec<(Option<String>, String)> = parsed
                .issues
                .iter()
                .filter(|issue| issue.severity == Severity::Error)
                .map(|issue| (issue.arg.clone(), code_name(issue.code)))
                .collect();
            assert_eq!(errors, expected_errors, "errors of {name:?}");
        }
    }

    #[test]
    fn heap_arguments_are_a_warning_not_an_error() {
        let parsed = parse_extra_args("-Xmx8G", GcPreset::Zgc);

        assert_eq!(parsed.first_error(), None);
        assert_eq!(parsed.issues.len(), 1);
        assert_eq!(parsed.issues[0].severity, Severity::Warning);
        assert_eq!(parsed.issues[0].code, IssueCode::HeapSize);
    }

    #[test]
    fn refuses_text_longer_than_the_limit() {
        let text = "-Xss1M ".repeat(MAX_EXTRA_ARGS_CHARS);

        let parsed = parse_extra_args(&text, GcPreset::Zgc);

        assert!(parsed.args.is_empty());
        assert_eq!(parsed.first_error().unwrap().code, IssueCode::TooLong);
    }

    #[test]
    fn composes_the_recommended_profile_in_the_dev_run_order() {
        let args = compose(&settings("")).unwrap();

        assert_eq!(
            args,
            [
                "--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED",
                "-Xms3G",
                "-Xmx3G",
                "-XX:+AlwaysPreTouch",
                "-XX:+DisableExplicitGC",
                "-XX:ReservedCodeCacheSize=512m",
                "-XX:+UseZGC",
                "-XX:+ZGenerational",
            ]
        );
    }

    #[test]
    fn composes_g1_with_the_players_arguments_last() {
        let mut settings = settings("-Xss1M");
        settings.gc = GcPreset::G1;
        settings.memory_gb = 2;
        settings.always_pre_touch = false;
        settings.disable_explicit_gc = false;
        settings.big_code_cache = false;

        let args = compose(&settings).unwrap();

        assert_eq!(
            args,
            [
                "--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED",
                "-Xms2G",
                "-Xmx2G",
                "-XX:+UseG1GC",
                "-XX:MaxGCPauseMillis=15",
                "-XX:G1HeapRegionSize=4M",
                "-XX:+ParallelRefProcEnabled",
                "-Xss1M",
            ]
        );
    }

    #[test]
    fn the_default_collector_adds_no_collector_flags() {
        let mut settings = settings("");
        settings.gc = GcPreset::Default;

        let args = compose(&settings).unwrap();

        assert!(!args.iter().any(|arg| arg.contains("Use")));
    }

    #[test]
    fn fails_closed_on_the_first_rejected_argument() {
        let error = compose(&settings("-Xss1M -javaagent:x.jar -cp y")).unwrap_err();

        assert_eq!(
            error,
            JvmArgsError::Rejected {
                arg: Some("-javaagent:x.jar".to_owned()),
                code: IssueCode::Agent,
            }
        );
    }

    #[test]
    fn rejects_memory_outside_the_range() {
        for gb in [0, MAX_MEMORY_GB + 1] {
            let mut settings = settings("");
            settings.memory_gb = gb;

            assert_eq!(
                compose(&settings).unwrap_err(),
                JvmArgsError::MemoryOutOfRange { gb }
            );
        }
    }

    #[test]
    fn rejection_serializes_with_a_kind_and_the_code() {
        let error = compose(&settings("-Dpvpclient.msaClientId=x")).unwrap_err();

        assert_eq!(
            serde_json::to_string(&error).unwrap(),
            r#"{"kind":"rejected","arg":"-Dpvpclient.msaClientId=x","code":"gameLogin"}"#
        );
    }
}
