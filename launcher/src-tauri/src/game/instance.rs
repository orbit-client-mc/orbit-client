//! The game folder the launcher owns (`%APPDATA%/PvPClient/instances/default`): the mods the
//! client needs, the intermediary mappings and the launcher's own log4j configuration.
//!
//! `mods/` is kept in step with the client, copying a jar only when it changed. Only stale copies
//! of the client's own jar are removed from it, whether built locally or published; anything else
//! the player put there is left alone.

use std::fs;
use std::io;
use std::path::{Path, PathBuf};

use super::GameError;
use super::sources::GameFiles;

/// The client's own jar, as the local build names it and as a downloaded release is saved. Only one
/// may be in `mods`: two copies of one mod id stop Fabric.
const CLIENT_JAR_PREFIXES: &[&str] = &["pvpclient-", "orbit-client-"];

/// The launcher's log4j configuration. Loom's does not work on 1.8.9 (`LoggerNamePatternSelector`
/// and `Queue` are plugins that this game's jar does not ship), so this one uses only standard
/// plugins. The layout is what `log::level_of_prefixed_line` reads.
pub const LOG4J_CONFIG: &str = r#"<?xml version="1.0" encoding="UTF-8"?>
<Configuration status="WARN">
  <Appenders>
    <Console name="SysOut" target="SYSTEM_OUT">
      <PatternLayout charset="UTF-8" pattern="[%d{HH:mm:ss}] [%t/%level] (%logger{1}) %msg{nolookups}%n"/>
    </Console>
    <RollingRandomAccessFile name="LatestFile" fileName="logs/latest.log" filePattern="logs/%d{yyyy-MM-dd}-%i.log.gz">
      <PatternLayout charset="UTF-8" pattern="[%d{HH:mm:ss}] [%t/%level] (%logger{1}) %msg{nolookups}%n"/>
      <Policies>
        <TimeBasedTriggeringPolicy/>
        <OnStartupTriggeringPolicy/>
      </Policies>
    </RollingRandomAccessFile>
  </Appenders>
  <Loggers>
    <Root level="info">
      <AppenderRef ref="SysOut"/>
      <AppenderRef ref="LatestFile"/>
    </Root>
  </Loggers>
</Configuration>
"#;

/// Paths a vanilla command line needs once the folder is ready.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct VanillaPrepared {
    pub log4j_config: PathBuf,
    /// Where LWJGL, JNA and Netty unpack their native libraries.
    pub natives_dir: PathBuf,
}

#[derive(Debug, Clone)]
pub struct Instance {
    dir: PathBuf,
}

/// Paths the command line needs once the folder is ready.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Prepared {
    pub log4j_config: PathBuf,
    /// A folder holding `mappings/mappings.tiny`, put on the classpath as Loader expects.
    pub intermediary_dir: PathBuf,
}

impl Instance {
    pub fn new(dir: PathBuf) -> Self {
        Self { dir }
    }

    /// The only instance for now, inside the launcher's data folder.
    pub fn default_in(data_dir: &Path) -> Self {
        Self::new(data_dir.join("instances").join("default"))
    }

    pub fn dir(&self) -> &Path {
        &self.dir
    }

    pub fn latest_log(&self) -> PathBuf {
        self.dir.join("logs").join("latest.log")
    }

    /// The folder of a vanilla version: nothing is copied into it, and `mods` is not touched.
    pub fn prepare_vanilla(&self) -> Result<VanillaPrepared, GameError> {
        let launcher_dir = self.dir.join(".pvpclient");
        let natives_dir = launcher_dir.join("natives");
        let log4j_config = launcher_dir.join("log4j2.xml");
        // Emptied first: the folder is on `java.library.path`, and a library a mod left there would
        // load on every later launch, isolated or not. Extracting the natives again is cheap.
        remove_dir_if_there(&natives_dir)
            .and_then(|()| fs::create_dir_all(&natives_dir))
            .and_then(|()| write_if_changed(&log4j_config, LOG4J_CONFIG))
            .map_err(|error| GameError::Instance {
                message: error.to_string(),
            })?;
        Ok(VanillaPrepared {
            log4j_config,
            natives_dir,
        })
    }

    /// `jar` is the client's own jar, built locally or downloaded.
    pub fn prepare(&self, jar: &Path, files: &GameFiles) -> Result<Prepared, GameError> {
        self.prepare_io(jar, files)
            .map_err(|error| GameError::Instance {
                message: error.to_string(),
            })
    }

    fn prepare_io(&self, jar: &Path, files: &GameFiles) -> io::Result<Prepared> {
        let launcher_dir = self.dir.join(".pvpclient");
        let wanted: Vec<&Path> = std::iter::once(jar)
            .chain(files.mods.iter().map(PathBuf::as_path))
            .collect();
        sync_mods(&self.dir.join("mods"), &wanted)?;

        let intermediary_dir = launcher_dir.join("intermediary");
        copy_if_changed(
            &files.intermediary_tiny,
            &intermediary_dir.join("mappings").join("mappings.tiny"),
        )?;

        let log4j_config = launcher_dir.join("log4j2.xml");
        write_if_changed(&log4j_config, LOG4J_CONFIG)?;
        Ok(Prepared {
            log4j_config,
            intermediary_dir,
        })
    }
}

fn sync_mods(mods_dir: &Path, wanted: &[&Path]) -> io::Result<()> {
    fs::create_dir_all(mods_dir)?;
    let wanted_names: Vec<_> = wanted.iter().filter_map(|path| path.file_name()).collect();
    for entry in fs::read_dir(mods_dir)?.filter_map(|entry| entry.ok()) {
        let name = entry.file_name();
        let text = name.to_string_lossy();
        let is_client_jar = CLIENT_JAR_PREFIXES
            .iter()
            .any(|prefix| text.starts_with(prefix))
            && text.ends_with(".jar");
        if is_client_jar && !wanted_names.contains(&name.as_os_str()) {
            fs::remove_file(entry.path())?;
        }
    }
    for source in wanted {
        let Some(name) = source.file_name() else {
            continue;
        };
        copy_if_changed(source, &mods_dir.join(name))?;
    }
    Ok(())
}

/// Copies when the target is missing or differs in size or modification time (a copy keeps the
/// source's time, so an untouched file is never copied twice).
fn copy_if_changed(source: &Path, target: &Path) -> io::Result<()> {
    let source_meta = fs::metadata(source)?;
    if let Ok(target_meta) = fs::metadata(target) {
        let same_time = source_meta.modified().ok() == target_meta.modified().ok();
        if target_meta.len() == source_meta.len() && same_time {
            return Ok(());
        }
    }
    if let Some(parent) = target.parent() {
        fs::create_dir_all(parent)?;
    }
    fs::copy(source, target)?;
    Ok(())
}

fn remove_dir_if_there(dir: &Path) -> io::Result<()> {
    match fs::remove_dir_all(dir) {
        Err(error) if error.kind() == io::ErrorKind::NotFound => Ok(()),
        other => other,
    }
}

fn write_if_changed(path: &Path, content: &str) -> io::Result<()> {
    if fs::read_to_string(path).is_ok_and(|current| current == content) {
        return Ok(());
    }
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent)?;
    }
    fs::write(path, content)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_library_left_in_the_natives_folder_is_gone_on_the_next_launch() {
        let dir = tempfile::TempDir::new().expect("temp");
        let instance = Instance::new(dir.path().to_owned());
        let natives = instance.prepare_vanilla().expect("prepares").natives_dir;
        std::fs::write(natives.join("planted.dll"), b"MZ").expect("plants");

        let natives = instance
            .prepare_vanilla()
            .expect("prepares again")
            .natives_dir;

        assert!(natives.is_dir());
        assert!(!natives.join("planted.dll").exists());
    }

    /// Java 8 to 18 write in the machine's own encoding unless the layout says otherwise, and the
    /// launcher reads the game's output as UTF-8.
    #[test]
    fn the_log_is_written_in_utf_8() {
        assert_eq!(
            LOG4J_CONFIG
                .matches(r#"<PatternLayout charset="UTF-8""#)
                .count(),
            LOG4J_CONFIG.matches("<PatternLayout").count()
        );
    }

    /// Versions up to 1.16.5 ship a log4j that looks up `${jndi:...}` inside messages, and ignores
    /// `formatMsgNoLookups`: only the pattern stops it.
    #[test]
    fn no_log_message_is_ever_looked_up() {
        assert_eq!(
            LOG4J_CONFIG.matches("%msg").count(),
            LOG4J_CONFIG.matches("%msg{nolookups}").count()
        );
        for other in ["%m%", "%m ", "%message"] {
            assert!(!LOG4J_CONFIG.contains(other), "{other}");
        }
    }
    use std::time::{Duration, SystemTime};

    use crate::game::project::ProjectJar;

    struct Fixture {
        _root: tempfile::TempDir,
        instance: Instance,
        jar: ProjectJar,
        files: GameFiles,
    }

    fn write(path: &Path, bytes: &[u8], age_secs: u64) {
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, bytes).unwrap();
        fs::File::options()
            .write(true)
            .open(path)
            .unwrap()
            .set_modified(SystemTime::now() - Duration::from_secs(age_secs))
            .unwrap();
    }

    fn fixture() -> Fixture {
        let root = tempfile::tempdir().unwrap();
        let cache = root.path().join("cache");
        write(&cache.join("pvpclient-0.1.0.jar"), b"client", 100);
        write(&cache.join("osl-core.jar"), b"osl", 100);
        write(
            &cache.join("calamus.tiny"),
            b"tiny\t2\t0\tofficial\tintermediary",
            100,
        );
        let jar = ProjectJar {
            path: cache.join("pvpclient-0.1.0.jar"),
            built_at: 0,
            newer_sources: 0,
            newest_source: None,
        };
        let files = GameFiles {
            libraries: Vec::new(),
            loader: Vec::new(),
            mods: vec![cache.join("osl-core.jar")],
            client_jar: cache.join("minecraft-client.jar"),
            intermediary_tiny: cache.join("calamus.tiny"),
            assets_dir: cache.join("assets"),
            asset_index: "1.8".to_owned(),
        };
        Fixture {
            instance: Instance::new(root.path().join("instance")),
            _root: root,
            jar,
            files,
        }
    }

    #[test]
    fn puts_the_client_and_its_mods_in_the_mods_folder() {
        let f = fixture();

        f.instance.prepare(&f.jar.path, &f.files).unwrap();

        let mods = f.instance.dir().join("mods");
        assert_eq!(
            fs::read(mods.join("pvpclient-0.1.0.jar")).unwrap(),
            b"client"
        );
        assert_eq!(fs::read(mods.join("osl-core.jar")).unwrap(), b"osl");
    }

    #[test]
    fn a_published_client_replaces_the_local_build_and_back() {
        let f = fixture();
        let mods = f.instance.dir().join("mods");
        f.instance.prepare(&f.jar.path, &f.files).unwrap();
        let published = f._root.path().join("orbit-client-0.2.0+mc1.8.9.jar");
        write(&published, b"published", 500);

        f.instance.prepare(&published, &f.files).unwrap();
        assert!(!mods.join("pvpclient-0.1.0.jar").exists());
        assert!(mods.join("orbit-client-0.2.0+mc1.8.9.jar").is_file());

        f.instance.prepare(&f.jar.path, &f.files).unwrap();
        assert!(mods.join("pvpclient-0.1.0.jar").is_file());
        assert!(!mods.join("orbit-client-0.2.0+mc1.8.9.jar").exists());
    }

    #[test]
    fn removes_an_old_copy_of_the_client_but_leaves_other_mods_alone() {
        let f = fixture();
        let mods = f.instance.dir().join("mods");
        write(&mods.join("pvpclient-0.0.9.jar"), b"old", 500);
        write(&mods.join("some-mod.jar"), b"players own", 500);

        f.instance.prepare(&f.jar.path, &f.files).unwrap();

        assert!(!mods.join("pvpclient-0.0.9.jar").exists());
        assert!(mods.join("some-mod.jar").exists());
    }

    #[test]
    fn does_not_copy_a_file_that_has_not_changed() {
        let f = fixture();
        f.instance.prepare(&f.jar.path, &f.files).unwrap();
        let target = f.instance.dir().join("mods").join("osl-core.jar");
        // A read-only target makes any attempt to copy over it fail, so success proves no copy.
        let original = fs::metadata(&target).unwrap().permissions();
        let mut read_only = original.clone();
        read_only.set_readonly(true);
        fs::set_permissions(&target, read_only).unwrap();

        let result = f.instance.prepare(&f.jar.path, &f.files);

        fs::set_permissions(&target, original).unwrap();
        result.unwrap();
    }

    #[test]
    fn restores_a_copy_whose_time_differs_from_the_source() {
        let f = fixture();
        f.instance.prepare(&f.jar.path, &f.files).unwrap();
        let target = f.instance.dir().join("mods").join("osl-core.jar");
        let source_time = fs::metadata(&target).unwrap().modified().unwrap();
        fs::File::options()
            .write(true)
            .open(&target)
            .unwrap()
            .set_modified(SystemTime::now())
            .unwrap();

        f.instance.prepare(&f.jar.path, &f.files).unwrap();

        assert_eq!(
            fs::metadata(&target).unwrap().modified().unwrap(),
            source_time
        );
    }

    #[test]
    fn copies_a_rebuilt_client_over_the_old_one() {
        let f = fixture();
        f.instance.prepare(&f.jar.path, &f.files).unwrap();
        write(&f.jar.path, b"a newer and longer client build", 10);

        f.instance.prepare(&f.jar.path, &f.files).unwrap();

        let copied = fs::read(f.instance.dir().join("mods/pvpclient-0.1.0.jar")).unwrap();
        assert_eq!(copied, b"a newer and longer client build");
    }

    #[test]
    fn makes_the_intermediary_folder_loader_expects() {
        let f = fixture();

        let prepared = f.instance.prepare(&f.jar.path, &f.files).unwrap();

        let tiny = prepared
            .intermediary_dir
            .join("mappings")
            .join("mappings.tiny");
        assert_eq!(
            fs::read(tiny).unwrap(),
            b"tiny\t2\t0\tofficial\tintermediary"
        );
    }

    #[test]
    fn writes_a_log4j_config_with_standard_plugins_only() {
        let f = fixture();

        let prepared = f.instance.prepare(&f.jar.path, &f.files).unwrap();

        let config = fs::read_to_string(prepared.log4j_config).unwrap();
        assert!(config.contains("[%d{HH:mm:ss}] [%t/%level]"));
        assert!(config.contains("%msg{nolookups}"));
        assert!(!config.contains("LoggerNamePatternSelector"));
        assert!(!config.contains("<Queue"));
    }

    #[test]
    fn reports_a_source_file_that_vanished() {
        let f = fixture();
        fs::remove_file(&f.jar.path).unwrap();

        let error = f.instance.prepare(&f.jar.path, &f.files).unwrap_err();

        assert!(matches!(error, GameError::Instance { .. }));
    }
}
