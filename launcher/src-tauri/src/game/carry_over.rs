//! Orbit moved from Minecraft 26.1.2 to 26.3, and each has its own game folder. The first use of the
//! new one starts from a copy of what the player had in the old one, which stays as it was: an
//! earlier launcher still plays it, and a world opened by 26.3 cannot go back.

use std::fs;
use std::io;
use std::path::{Path, PathBuf};

use super::target::{LaunchTarget, PREVIOUS_ORBIT_ID};
use crate::import::packs::{copy_tree, remove};

/// The mods built for the old version with their record, and what is written again.
const LEFT_BEHIND: [&str; 10] = [
    "mods",
    "instance.json",
    ".fabric",
    ".cache",
    ".pvpclient",
    "downloads",
    "logs",
    "debug",
    "debug-profile.json",
    "crash-reports",
];
const STAGING: &str = "26.3-orbit.part";
/// The reports Java leaves when it crashes.
const LEFT_BEHIND_PREFIXES: [&str; 2] = ["hs_err_pid", "replay_pid"];

/// Does nothing unless `id` is Orbit's and its folder does not exist yet. Call while holding the
/// install lock, before anything is written in that folder.
pub fn carry_over(data_dir: &Path, id: &str) -> io::Result<()> {
    let orbit = LaunchTarget::Orbit263;
    if id != orbit.id() {
        return Ok(());
    }
    copy_previous(&orbit.instance_dir(data_dir)).map_err(|error| {
        let message =
            format!("could not copy your settings from {PREVIOUS_ORBIT_ID}, which stays: {error}");
        io::Error::new(error.kind(), message)
    })
}

/// The folder `instance_dir` was copied from, when there is one: what was true of it, such as having
/// run isolated, holds for the files that came from it.
pub fn previous_of(instance_dir: &Path) -> io::Result<Option<PathBuf>> {
    let is_orbit = instance_dir
        .file_name()
        .is_some_and(|name| name == LaunchTarget::Orbit263.id().as_str());
    let previous = instance_dir.with_file_name(PREVIOUS_ORBIT_ID);
    Ok((is_orbit && is_folder(&previous)?).then_some(previous))
}

fn copy_previous(target: &Path) -> io::Result<()> {
    if target.try_exists()? {
        return Ok(());
    }
    let Some(source) = previous_of(target)? else {
        return Ok(());
    };
    // Copied aside and renamed at the end: half a folder would count as already brought over.
    let staging = target.with_file_name(STAGING);
    remove(&staging)?;
    copy_into(&source, &staging)
        .and_then(|()| fs::rename(&staging, target))
        .inspect_err(|_| {
            // Best effort, to give the space back: the copy's own error is the one worth reporting.
            let _ = remove(&staging);
        })
}

fn copy_into(source: &Path, staging: &Path) -> io::Result<()> {
    fs::create_dir(staging)?;
    for entry in fs::read_dir(source)? {
        let entry = entry?;
        let name = entry.file_name();
        if is_left_behind(&name.to_string_lossy()) {
            continue;
        }
        copy_tree(&entry.path(), &staging.join(&name), 0).map_err(|error| {
            io::Error::new(error.kind(), format!("{}: {error}", name.to_string_lossy()))
        })?;
    }
    Ok(())
}

/// A link is not followed: the game could have made it point anywhere.
fn is_folder(path: &Path) -> io::Result<bool> {
    match fs::symlink_metadata(path) {
        Ok(found) => Ok(found.is_dir()),
        Err(error) if error.kind() == io::ErrorKind::NotFound => Ok(false),
        Err(error) => Err(error),
    }
}

fn is_left_behind(name: &str) -> bool {
    LEFT_BEHIND
        .iter()
        .any(|left| name.eq_ignore_ascii_case(left))
        || LEFT_BEHIND_PREFIXES
            .iter()
            .any(|prefix| name.starts_with(prefix))
}

#[cfg(test)]
mod tests {
    use std::fs;
    use std::path::PathBuf;

    use super::*;

    const ORBIT: &str = "26.3-orbit";

    fn write(root: &Path, file: &str) {
        let path = root.join(file);
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, file).unwrap();
    }

    fn folders(data: &Path) -> (PathBuf, PathBuf) {
        let instances = data.join("instances");
        (instances.join("26.1.2-orbit"), instances.join(ORBIT))
    }

    #[test]
    fn copies_what_is_the_players_and_leaves_the_old_folder_as_it_was() {
        let data = tempfile::tempdir().unwrap();
        let (old, new) = folders(data.path());
        let kept = [
            "options.txt",
            "servers.dat",
            "config/pvpclient.json",
            "saves/New World/level.dat",
            "resourcepacks/pack.zip",
            "shaderpacks/shader.zip",
            "journeymap/waypoints.json",
        ];
        for file in kept {
            write(&old, file);
        }

        carry_over(data.path(), ORBIT).unwrap();

        for file in kept {
            assert_eq!(fs::read_to_string(new.join(file)).unwrap(), file);
            assert!(old.join(file).is_file(), "{file}");
        }
    }

    #[test]
    fn leaves_out_the_mods_their_record_and_what_is_written_again() {
        let data = tempfile::tempdir().unwrap();
        let (old, new) = folders(data.path());
        write(&old, "options.txt");
        let left = [
            "mods/sodium-26.1.2.jar",
            "instance.json",
            ".fabric/cache",
            ".cache/a",
            ".pvpclient/log4j2.xml",
            "downloads/a",
            "logs/latest.log",
            "debug/a",
            "debug-profile.json",
            "crash-reports/a.txt",
            "hs_err_pid1.log",
            "replay_pid1.log",
        ];
        for file in left {
            write(&old, file);
        }

        carry_over(data.path(), ORBIT).unwrap();

        assert!(new.join("options.txt").is_file());
        for file in left {
            assert!(!new.join(file).exists(), "{file}");
        }
    }

    #[test]
    fn never_touches_a_folder_that_is_already_there() {
        let data = tempfile::tempdir().unwrap();
        let (old, new) = folders(data.path());
        write(&old, "options.txt");
        write(&new, "mods/added.jar");

        carry_over(data.path(), ORBIT).unwrap();

        assert!(!new.join("options.txt").exists());
    }

    #[test]
    fn does_nothing_for_another_choice_or_without_an_old_folder() {
        let data = tempfile::tempdir().unwrap();
        let (old, new) = folders(data.path());

        carry_over(data.path(), ORBIT).unwrap();
        assert!(!new.exists());

        write(&old, "options.txt");
        carry_over(data.path(), "26.3-fabric").unwrap();
        assert!(!new.exists());
        assert!(!new.with_file_name("26.3-fabric").exists());
    }

    #[test]
    fn a_copy_that_fails_leaves_no_new_folder_and_the_next_one_starts_over() {
        let data = tempfile::tempdir().unwrap();
        let (old, new) = folders(data.path());
        write(&old, "options.txt");
        let deep = format!("saves/{}file", "d/".repeat(40));
        write(&old, &deep);

        let error = carry_over(data.path(), ORBIT).unwrap_err();
        assert!(error.to_string().contains("saves"), "{error}");
        assert!(!new.exists());
        assert!(!new.with_file_name(STAGING).exists());

        fs::remove_dir_all(old.join("saves")).unwrap();
        carry_over(data.path(), ORBIT).unwrap();

        assert!(new.join("options.txt").is_file());
        assert!(!new.join("saves").exists());
    }

    #[test]
    fn only_orbit_has_a_previous_folder_and_only_when_it_is_there() {
        let data = tempfile::tempdir().unwrap();
        let (old, new) = folders(data.path());
        assert_eq!(previous_of(&new).unwrap(), None);

        write(&old, "options.txt");

        assert_eq!(previous_of(&new).unwrap(), Some(old));
        assert_eq!(
            previous_of(&new.with_file_name("26.3-fabric")).unwrap(),
            None
        );
    }

    #[test]
    fn does_not_follow_a_link_out_of_the_old_folder() {
        let data = tempfile::tempdir().unwrap();
        let outside = tempfile::tempdir().unwrap();
        write(outside.path(), "secret.txt");
        let (old, new) = folders(data.path());
        write(&old, "options.txt");
        // A junction, which needs no special rights.
        let made = std::process::Command::new("cmd")
            .args(["/c", "mklink", "/J"])
            .arg(old.join("config"))
            .arg(outside.path())
            .output()
            .unwrap();
        assert!(made.status.success(), "{made:?}");

        carry_over(data.path(), ORBIT).unwrap();

        assert!(!new.join("config").exists());
        assert!(outside.path().join("secret.txt").is_file());
    }
}
