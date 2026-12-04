//! The AppContainer really keeps a process in: it cannot read a file outside its grants, and can
//! write in its own folder. Windows only. Each test makes its own AppContainer profile and removes
//! it at the end.
//!
//! They need the one-time administrator setup on this PC (the launcher's Security tab does it);
//! without it they say so and pass, before changing anything.

#![cfg(windows)]

use std::path::{Path, PathBuf};
use std::process::ExitStatus;

use launcher_lib::game::sandbox::{self, Containment};
use tempfile::TempDir;
use tokio::io::AsyncReadExt;

const SECRET: &str = "the player's private data";

fn cmd() -> PathBuf {
    let root = std::env::var_os("SystemRoot").unwrap_or_else(|| r"C:\Windows".into());
    Path::new(&root).join("System32").join("cmd.exe")
}

/// Removes the profile even when the test fails.
struct Profile(String);

impl Drop for Profile {
    fn drop(&mut self) {
        if let Err(error) = sandbox::delete(&self.0) {
            eprintln!("could not remove the test AppContainer {}: {error}", self.0);
        }
    }
}

fn containment(test: &str, instance: &Path) -> (Containment, Profile) {
    let name = format!("pvpclient.game.test-{test}-{}", std::process::id());
    let containment = Containment {
        name: name.clone(),
        instance_dir: instance.to_owned(),
        readable: Vec::new(),
        // Inside the instance, which is deleted with it.
        ledger: instance.join("grants.tsv"),
    };
    (containment, Profile(name))
}

/// Both pipes at once: reading one to its end first would leave the other full and the child stuck.
async fn read_both(child: &mut sandbox::ContainedChild) -> (String, String) {
    let (mut stdout, mut stderr) = (
        child.take_stdout().expect("stdout"),
        child.take_stderr().expect("stderr"),
    );
    let (mut out, mut err) = (String::new(), String::new());
    let (read_out, read_err) = tokio::join!(
        stdout.read_to_string(&mut out),
        stderr.read_to_string(&mut err)
    );
    // A broken pipe at the end is how a pipe ends on Windows; what was read is kept.
    drop((read_out, read_err));
    (out, err)
}

/// Whether this PC still lacks the administrator setup, said once per test.
fn without_setup(test: &str) -> bool {
    let missing = sandbox::needs_admin_setup().expect("checks the setup");
    if missing {
        eprintln!("{test}: skipped, the isolation setup has not been done on this PC");
    }
    missing
}

/// Runs `cmd.exe` with `args` inside `containment`: its exit, stdout and stderr.
async fn run_contained(containment: &Containment, args: &[&str]) -> (ExitStatus, String, String) {
    let container = sandbox::prepare(containment).expect("prepares the AppContainer");
    let args: Vec<String> = args.iter().map(|arg| (*arg).to_owned()).collect();
    let mut child = sandbox::spawn(&container, &cmd(), &args, &containment.instance_dir, &[])
        .expect("starts inside the AppContainer");
    let (out, err) = read_both(&mut child).await;
    let status = child.wait().await.expect("waits");
    (status, out, err)
}

#[tokio::test]
async fn a_contained_process_cannot_read_a_file_outside_its_grants() {
    if without_setup("a_contained_process_cannot_read_a_file_outside_its_grants") {
        return;
    }
    let instance = TempDir::new().expect("temp");
    let outside = TempDir::new().expect("temp");
    let secret = outside.path().join("secret.txt");
    std::fs::write(&secret, SECRET).expect("writes");
    let secret = secret.to_string_lossy().into_owned();
    // Without isolation the same command reads it, so a failure below is the sandbox's doing.
    let plain = std::process::Command::new(cmd())
        .args(["/d", "/c", "type", &secret])
        .output()
        .expect("runs");
    assert!(String::from_utf8_lossy(&plain.stdout).contains(SECRET));
    let (containment, _profile) = containment("read", instance.path());

    let (status, out, err) = run_contained(&containment, &["/d", "/c", "type", &secret]).await;

    assert!(!out.contains(SECRET), "read the secret: {out}");
    assert!(!status.success(), "type succeeded; stderr: {err}");
}

#[tokio::test]
async fn a_contained_process_writes_in_its_instance_and_its_output_arrives() {
    if without_setup("a_contained_process_writes_in_its_instance_and_its_output_arrives") {
        return;
    }
    let instance = TempDir::new().expect("temp");
    let (containment, _profile) = containment("write", instance.path());

    let (status, out, err) = run_contained(
        &containment,
        &["/d", "/c", "echo isolated>made.txt&&echo done"],
    )
    .await;

    assert!(status.success(), "stdout: {out} stderr: {err}");
    assert!(out.contains("done"), "stdout: {out}");
    let made = std::fs::read_to_string(instance.path().join("made.txt")).expect("file made");
    assert!(made.contains("isolated"));
}

#[tokio::test]
async fn a_contained_process_cannot_write_next_to_its_instance() {
    if without_setup("a_contained_process_cannot_write_next_to_its_instance") {
        return;
    }
    let parent = TempDir::new().expect("temp");
    let instance = parent.path().join("instance");
    std::fs::create_dir(&instance).expect("creates");
    let (containment, _profile) = containment("escape", &instance);

    let (status, _out, err) =
        run_contained(&containment, &["/d", "/c", r"echo x>..\escaped.txt"]).await;

    assert!(
        !parent.path().join("escaped.txt").exists(),
        "wrote outside; stderr: {err}"
    );
    assert!(!status.success());
}

/// The folders above the instance can be listed, which Java needs, but what is in them cannot be
/// read: `launcher.json` sits that way next to `instances/`.
#[tokio::test]
async fn a_file_in_a_parent_folder_can_be_seen_but_not_read() {
    if without_setup("a_file_in_a_parent_folder_can_be_seen_but_not_read") {
        return;
    }
    let parent = TempDir::new().expect("temp");
    let instance = parent.path().join("instance");
    std::fs::create_dir(&instance).expect("creates");
    std::fs::write(parent.path().join("secret.txt"), SECRET).expect("writes");
    let (containment, _profile) = containment("parent", &instance);

    let (_status, listed, _err) = run_contained(&containment, &["/d", "/c", r"dir /b .."]).await;
    let (status, out, err) =
        run_contained(&containment, &["/d", "/c", r"type ..\secret.txt"]).await;

    assert!(
        listed.contains("secret.txt"),
        "the parent was not listable: {listed}"
    );
    assert!(!out.contains(SECRET), "read the secret: {out}");
    assert!(!status.success(), "type succeeded; stderr: {err}");
}

/// The launcher's own variables can hold tokens; the game gets only the ones Windows and Java need.
/// `cargo test` sets `CARGO_MANIFEST_DIR` for this process, and it is not one of them.
#[tokio::test]
async fn a_contained_process_gets_only_the_variables_it_needs() {
    if without_setup("a_contained_process_gets_only_the_variables_it_needs") {
        return;
    }
    assert!(
        std::env::var_os("CARGO_MANIFEST_DIR").is_some(),
        "run through cargo test"
    );
    let instance = TempDir::new().expect("temp");
    let (containment, _profile) = containment("env", instance.path());

    let (status, out, err) = run_contained(&containment, &["/d", "/c", "set"]).await;

    assert!(status.success(), "stderr: {err}");
    let names: Vec<String> = out
        .lines()
        .filter_map(|line| line.split_once('='))
        .map(|(name, _)| name.to_uppercase())
        .collect();
    assert!(names.contains(&"SYSTEMROOT".to_owned()), "{out}");
    assert!(!names.contains(&"CARGO_MANIFEST_DIR".to_owned()), "{out}");
}

/// What the game starts and leaves running ends with it: nothing contained runs on unwatched.
/// PowerShell, started by the contained `cmd`, writes a file after a pause; when `cmd` waits for it
/// the file appears, and when `cmd` ends first it never does.
#[tokio::test]
async fn what_the_game_leaves_running_ends_with_it() {
    if without_setup("what_the_game_leaves_running_ends_with_it") {
        return;
    }
    // No quotes: `cmd` does not read the escaped ones the command line would need.
    let late = "powershell -NoProfile -NonInteractive -Command Start-Sleep 2; ni late.txt";
    let waited = TempDir::new().expect("temp");
    let (control, _control_profile) = containment("job-waited", waited.path());
    let (status, _out, err) = run_contained(&control, &["/d", "/c", late]).await;
    assert!(
        status.success(),
        "PowerShell did not run in the container: {err}"
    );
    assert!(
        waited.path().join("late.txt").exists(),
        "the control wrote nothing"
    );

    let left = TempDir::new().expect("temp");
    let (contained, _profile) = containment("job-left", left.path());
    let (status, _out, err) =
        run_contained(&contained, &["/d", "/c", &format!("start /b {late}")]).await;
    tokio::time::sleep(std::time::Duration::from_secs(4)).await;

    assert!(status.success(), "stderr: {err}");
    assert!(
        !left.path().join("late.txt").exists(),
        "it outlived the game"
    );
}

/// Runs `ORBIT_SANDBOX_JAVA` with the arguments in `ORBIT_SANDBOX_ARGS` (split on `|`) inside an
/// AppContainer that may read the Java home, and prints what it says. For finding out what Java
/// needs; it grants the AppContainer capability read access to that Java's folder.
#[tokio::test]
#[ignore = "grants the game files capability on a real Java folder"]
async fn java_inside_an_app_container() {
    let java = PathBuf::from(std::env::var_os("ORBIT_SANDBOX_JAVA").expect("ORBIT_SANDBOX_JAVA"));
    let args = std::env::var("ORBIT_SANDBOX_ARGS").unwrap_or_else(|_| "-version".to_owned());
    let args: Vec<String> = args.split('|').map(str::to_owned).collect();
    let instance = TempDir::new().expect("temp");
    let data = TempDir::new().expect("temp");
    let java = sandbox::locate_java(&java).expect("a Java home");
    let mut containment =
        Containment::for_instance(data.path(), instance.path(), &java.home).expect("contains");
    containment.name = format!("pvpclient.game.test-java-{}", std::process::id());
    let _profile = Profile(containment.name.clone());
    let container = sandbox::prepare(&containment).expect("prepares");

    let mut child =
        sandbox::spawn(&container, &java.executable, &args, instance.path(), &[]).expect("starts");
    let (out, err) = read_both(&mut child).await;
    let status = child.wait().await.expect("waits");

    println!("status: {status:?}\n--- stdout\n{out}\n--- stderr\n{err}");
    assert!(status.success());
}

/// Which folders on the way to the user's files an AppContainer can list, as `FindFirstFile`
/// (and so Java's `toRealPath`) needs. Prints what it finds.
#[tokio::test]
#[ignore = "only prints what this machine allows"]
async fn which_parent_folders_an_app_container_can_list() {
    let instance = TempDir::new().expect("temp");
    let (containment, _profile) = containment("list", instance.path());
    // cmd does not read quotes the way the C runtime does, so the script has none.
    let home = std::env::var("USERPROFILE").expect("USERPROFILE");
    assert!(
        !home.contains(' '),
        "a home folder with spaces needs another script"
    );
    let instance = instance.path().display();
    let script = format!(
        r#"for %d in ({instance} C:\Windows C:\ C:\Users {home} {home}\AppData {home}\.jdks) do @(dir /b %d >nul 2>nul && echo listable %d || echo DENIED %d)"#
    );

    let (_status, out, err) = run_contained(&containment, &["/d", "/c", &script]).await;

    println!("{out}{err}");
}

/// Removes the AppContainer profiles named in `ORBIT_SANDBOX_FORGET`, separated by commas.
#[test]
#[ignore = "removes AppContainer profiles from this machine"]
fn forgets_the_profiles_in_orbit_sandbox_forget() {
    let names = std::env::var("ORBIT_SANDBOX_FORGET").expect("ORBIT_SANDBOX_FORGET");
    for name in names.split(',').filter(|name| !name.is_empty()) {
        println!("{name}: {:?}", sandbox::delete(name));
    }
}

/// The launcher keeps the account's refresh token in Windows' credential store: the container must
/// not see it there.
#[tokio::test]
#[ignore = "reads what this PC's credential store lists"]
async fn the_credential_store_is_out_of_reach() {
    if without_setup("the_credential_store_is_out_of_reach") {
        return;
    }
    let outside = std::process::Command::new("cmdkey")
        .arg("/list")
        .output()
        .expect("runs");
    let outside = String::from_utf8_lossy(&outside.stdout).to_lowercase();
    assert!(
        outside.contains("pvpclient"),
        "nothing of the launcher to look for"
    );
    let instance = TempDir::new().expect("temp");
    let (containment, _profile) = containment("credentials", instance.path());

    let (_status, out, err) = run_contained(&containment, &["/d", "/c", "cmdkey /list"]).await;

    println!("inside: {out}{err}");
    assert!(
        !out.to_lowercase().contains("pvpclient"),
        "the container saw it: {out}"
    );
}
