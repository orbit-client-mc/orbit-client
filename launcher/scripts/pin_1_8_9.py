"""Writes launcher/src-tauri/src/game/sources/pack-1.8.9.json: every file the 1.8.9 client needs
besides its own jar, pinned by address, size and hash, so the launcher can start it on a PC without
this repository's build.

Run it from the repository root after `./gradlew :configureClientLaunch` in mod/legacy/, which writes
Loom's classpath list: it reads that list and hashes the files Gradle already has. A file is only
pinned to a repository whose own published SHA-1 matches the local copy.

    (cd mod/legacy && ./gradlew :configureClientLaunch)
    python launcher/scripts/pin_1_8_9.py
"""

import hashlib
import json
import os
import re
import sys
import urllib.error
import urllib.request

MINECRAFT = "1.8.9"
CLASSPATH_LIST = os.path.join("mod", "legacy", ".gradle", "loom-cache", "remapClasspath.txt")
OUT = os.path.join("launcher", "src-tauri", "src", "game", "sources", "pack-1.8.9.json")
# Tried in this order; the first whose checksum matches wins. The first two are already trusted
# by the launcher for other files.
REPOSITORIES = [
    "https://libraries.minecraft.net/",
    "https://maven.fabricmc.net/",
    "https://repo1.maven.org/maven2/",
    "https://maven.ornithemc.net/releases/",
]
MODRINTH_BY_HASH = "https://api.modrinth.com/v2/version_file/"
ORNITHE_PROFILE = "https://meta.ornithemc.net/v3/versions/gen2/fabric-loader/{minecraft}/{loader}/profile/json"
MOJANG_MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
INTERMEDIARY = ("net.ornithemc", "calamus-intermediary-gen2", MINECRAFT, "calamus-intermediary-gen2-1.8.9-v2.jar")
USER_AGENT = "orbit-launcher-pinning"
GRADLE_PATH = re.compile(r"files-2\.1/([^/]+)/([^/]+)/([^/]+)/[0-9a-f]+/([^/]+)$")


def get(url: str) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=30) as response:
        return response.read()


def role(segments: list[str]) -> str | None:
    """The same split as the launcher's `sources::classify`."""
    has = segments.__contains__
    pairs = list(zip(segments, segments[1:]))
    file = segments[-1]
    if (has("org.lwjgl") or has("io.github.moehreag.legacy-lwjgl3") or has("org.jetbrains")
            or has("org.quiltmc.parsers") or has("vendored") or file.startswith("minecraft-merged-")):
        return None
    if (has("net.ornithemc.osl-gen2") or ("net.ornithemc", "conditional-mixin") in pairs
            or ("io.github.moehreag", "legacy-lwjgl3") in pairs):
        return "mod"
    if ("net.fabricmc", "fabric-loader") in pairs:
        return "loader"
    return "library"


def maven_path(group: str, artifact: str, version: str, file: str) -> str:
    return f"{group.replace('.', '/')}/{artifact}/{version}/{file}"


def published_sha1(url: str) -> str | None:
    """The `.sha1` a repository publishes, or None when it does not have the file. Any other
    failure stops the script: a repository that did not answer must not move a file elsewhere."""
    try:
        text = get(url + ".sha1").decode()
    except urllib.error.HTTPError as error:
        if error.code == 404:
            return None
        sys.exit(f"{url}.sha1: HTTP {error.code}")
    except (urllib.error.URLError, TimeoutError) as error:
        sys.exit(f"{url}.sha1: {error}")
    parts = text.split()
    return parts[0].strip().lower() if parts else None


def locate(path: str, sha1: str) -> str:
    for repository in REPOSITORIES:
        if published_sha1(repository + path) == sha1:
            return repository + path
    # Some mods are only on their author's own Maven; Modrinth, which the launcher already
    # trusts, often has the very same file.
    try:
        version = json.loads(get(f"{MODRINTH_BY_HASH}{sha1}?algorithm=sha1"))
    except urllib.error.HTTPError as error:
        if error.code != 404:
            sys.exit(f"Modrinth: HTTP {error.code}")
        version = {"files": []}
    for file in version["files"]:
        if file["hashes"]["sha1"] == sha1:
            return file["url"]
    sys.exit(f"no repository publishes {path} with SHA-1 {sha1}")


def pinned(group: str, artifact: str, version: str, file: str, data: bytes) -> dict:
    sha1 = hashlib.sha1(data).hexdigest()
    path = maven_path(group, artifact, version, file)
    return {"path": path, "url": locate(path, sha1), "sha1": sha1, "size": len(data)}


def main() -> None:
    entries = [
        entry.strip().replace("\\", "/")
        for entry in open(CLASSPATH_LIST, encoding="utf-8").read().split(os.pathsep)
        if entry.strip()
    ]
    loader_versions = [m.group(3) for m in map(GRADLE_PATH.search, entries)
                       if m and m.group(1) == "net.fabricmc" and m.group(2) == "fabric-loader"]
    if len(loader_versions) != 1:
        sys.exit(f"expected one Fabric Loader in Loom's list, found {loader_versions}")
    loader_version = loader_versions[0]

    libraries, loader, mods = [], [], []
    # ASM and Mixin start the loader; Loom keeps them off its list, Ornithe's launch profile has them.
    profile = ORNITHE_PROFILE.format(minecraft=MINECRAFT, loader=loader_version)
    for library in json.loads(get(profile))["libraries"]:
        group, artifact, version = library["name"].split(":")
        if group == "org.ow2.asm" or artifact == "sponge-mixin":
            file = f"{artifact}-{version}.jar"
            item = pinned(group, artifact, version, file,
                          get(library["url"] + maven_path(group, artifact, version, file)))
            print(f"{'loader':8} {item['url']}")
            loader.append(item)
    for entry in entries:
        kind = role(entry.split("/"))
        if kind is None:
            continue
        match = GRADLE_PATH.search(entry)
        if not match:
            sys.exit(f"not a Gradle cache file: {entry}")
        with open(entry, "rb") as handle:
            item = pinned(*match.groups(), handle.read())
        print(f"{kind:8} {item['url']}")
        {"library": libraries, "loader": loader, "mod": mods}[kind].append(item)

    group, artifact, version, file = INTERMEDIARY
    intermediary = pinned(group, artifact, version, file,
                          get(REPOSITORIES[3] + maven_path(group, artifact, version, file)))

    listed = json.loads(get(MOJANG_MANIFEST))
    meta_url = next(v["url"] for v in listed["versions"] if v["id"] == MINECRAFT)
    meta = json.loads(get(meta_url))
    client = meta["downloads"]["client"]
    index = meta["assetIndex"]

    pack = {
        "minecraft": MINECRAFT,
        "loader": loader_version,
        "client": {"url": client["url"], "sha1": client["sha1"], "size": client["size"]},
        "assetIndex": {"id": index["id"], "url": index["url"], "sha1": index["sha1"], "size": index["size"]},
        "intermediary": intermediary,
        "libraries": libraries,
        "loaderLibraries": loader,
        "mods": mods,
    }
    with open(OUT, "w", encoding="utf-8", newline="\n") as handle:
        json.dump(pack, handle, indent=2)
        handle.write("\n")
    print(f"wrote {OUT}: {len(libraries)} libraries, {len(loader)} loader, {len(mods)} mods")


if __name__ == "__main__":
    main()
