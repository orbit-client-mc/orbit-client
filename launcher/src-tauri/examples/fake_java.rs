//! A stand-in for `java.exe`, used by the launcher's integration tests. It never starts a game: it
//! behaves as told by `--mode` (or by the `fake-java.mode` file in its working directory) and exits.
//! `cargo test` builds it with the other examples.
//!
//! Modes (with `--run-ms N` where a run time applies):
//! - `ok`: logs the lines of a normal start, including the one that marks the game as running.
//! - `crash`: logs an error and a stack trace, writes to stderr and exits 1.
//! - `echo-args`: prints every argument it received (to check the token is scrubbed).
//! - `flood`: writes about 2 MB to stdout and 2 MB to stderr at the same time.
//! - `hang`: logs one line and then sleeps until killed.
//! - `quiet`: starts, prints no marker, and runs for `--run-ms`.
//! - `env`: prints the variables a launcher must scrub, or `unset`.
//! - `hs-err`: like a JVM that dies: writes `hs_err_pid<pid>.log` (with the command line in it) and exits 1.
//!
//! With `-version` it prints a banner on stderr like the real thing, taking the version number from
//! a `<exe>.version` file next to it (default 21.0.2).

use std::io::Write;
use std::time::Duration;

const FLOOD_LINES: usize = 20_000;
const MODE_FILE: &str = "fake-java.mode";

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    if args.iter().any(|arg| arg == "-version") {
        print_version_banner();
        return;
    }
    let value_of = |flag: &str| {
        args.iter()
            .position(|arg| arg == flag)
            .and_then(|at| args.get(at + 1).cloned())
    };
    // A launch built by the launcher cannot carry `--mode` (the extra arguments only let real JVM
    // options through), so a test through `GameService` leaves the mode in `fake-java.mode` in the
    // game folder, which is the working directory.
    let mode = value_of("--mode")
        .or_else(|| {
            std::fs::read_to_string(MODE_FILE)
                .ok()
                .map(|text| text.trim().to_owned())
        })
        .unwrap_or_else(|| "ok".to_owned());
    let run_ms: u64 = value_of("--run-ms")
        .and_then(|v| v.parse().ok())
        .unwrap_or(0);
    match mode.as_str() {
        "ok" => ok(run_ms),
        "crash" => crash(),
        "echo-args" => echo_args(&args),
        "flood" => flood(),
        "hang" => hang(),
        "quiet" => quiet(run_ms),
        "env" => print_env(),
        "hs-err" => hs_err(&args),
        other => {
            eprintln!("unknown mode {other}");
            std::process::exit(2);
        }
    }
}

fn print_version_banner() {
    let version = std::env::current_exe()
        .ok()
        .and_then(|exe| {
            let mut sidecar = exe.into_os_string();
            sidecar.push(".version");
            std::fs::read_to_string(sidecar).ok()
        })
        .map(|text| text.trim().to_owned())
        .unwrap_or_else(|| "21.0.2".to_owned());
    eprintln!("openjdk version \"{version}\" 2024-01-16 LTS");
    eprintln!("OpenJDK Runtime Environment Corretto-{version}.13.1 (build {version}+13-LTS)");
    eprintln!(
        "OpenJDK 64-Bit Server VM Corretto-{version}.13.1 (build {version}+13-LTS, mixed mode, sharing)"
    );
}

fn line(text: &str) {
    println!("{text}");
    // A closed pipe means the launcher stopped listening; there is nothing useful to do about it.
    let _ = std::io::stdout().flush();
}

fn ok(run_ms: u64) {
    line(&format!(
        "[04:07:41] [main/INFO] (fake) args: {}",
        std::env::args().skip(1).collect::<Vec<_>>().join(" ")
    ));
    line(
        "[04:07:42] [main/INFO] (FabricLoader/GameProvider) Loading Minecraft 1.8.9 with Fabric Loader 0.20.1",
    );
    line("[04:07:44] [main/INFO] (FabricLoader) Loading 74 mods:");
    line("\t- fabricloader 0.20.1");
    line("[04:07:47] [main/WARN] (FabricLoader) Found 1 non-fabric mod:");
    line("[04:07:57] [Client thread/INFO] (PvPClient/Performance) Adaptive vsync enabled");
    line(
        "[04:07:58] [Client thread/INFO] (PvPClient) PvPClient started on Java 21.0.2+13-LTS with modules [pvp]",
    );
    std::thread::sleep(Duration::from_millis(run_ms));
}

fn crash() {
    line("[04:07:49] [main/ERROR] (Minecraft) Unable to launch");
    line("java.lang.IllegalStateException: boom");
    line("\tat net.minecraft.Foo.bar(Foo.java:1)");
    eprintln!("Exception in thread \"main\" java.lang.IllegalStateException: boom");
    std::process::exit(1);
}

fn hs_err(args: &[String]) {
    let report = format!(
        "# A fatal error has been detected by the Java Runtime Environment:

VM Arguments:
java_command: fake {}
",
        args.join(" ")
    );
    let path = format!("hs_err_pid{}.log", std::process::id());
    if let Err(error) = std::fs::write(&path, report) {
        eprintln!("could not write {path}: {error}");
    }
    std::process::exit(1);
}

fn echo_args(args: &[String]) {
    line(&format!("args: {}", args.join(" ")));
    line("[04:07:49] [main/INFO] (x) Setting user with token in the message");
}

fn flood() {
    let to_stderr = std::thread::spawn(|| {
        for n in 0..FLOOD_LINES {
            eprintln!(
                "[04:07:49] [main/WARN] (flood) stderr line {n} {}",
                "y".repeat(80)
            );
        }
    });
    for n in 0..FLOOD_LINES {
        println!(
            "[04:07:49] [main/INFO] (flood) stdout line {n} {}",
            "x".repeat(80)
        );
    }
    to_stderr
        .join()
        .expect("the stderr thread of a test helper panicked");
}

fn hang() {
    line(
        "[04:07:49] [main/INFO] (PvPClient) PvPClient started on Java 21.0.2+13-LTS with modules [pvp]",
    );
    std::thread::sleep(Duration::from_secs(120));
}

fn quiet(run_ms: u64) {
    line("[04:07:49] [main/INFO] (x) still loading");
    std::thread::sleep(Duration::from_millis(run_ms));
}

fn print_env() {
    for name in [
        "JAVA_TOOL_OPTIONS",
        "_JAVA_OPTIONS",
        "JDK_JAVA_OPTIONS",
        "JAVA_OPTIONS",
        "PVPCLIENT_TEST_SCRUB",
    ] {
        match std::env::var(name) {
            Ok(value) => line(&format!("{name}={value}")),
            Err(_) => line(&format!("{name}=unset")),
        }
    }
}
