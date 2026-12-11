# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Stack
Confirmed by the user: Tauri 2 desktop shell (Rust backend) with a React + TypeScript + Tailwind + shadcn/ui front end in the webview. Windows is the development machine; other desktop OSes are undecided.

## Users
Minecraft 1.8.9 PvP players who want the PvPClient game client without hand-assembling a Fabric/Ornithe instance, a Java 21 runtime and JVM flags. They open the launcher many times a week, usually to press Play and sometimes to change account, RAM/GC settings, or toggle client modules. Distribution is public, so strangers must be able to install and run it unaided.

## Product Purpose
A desktop launcher in the vein of Lunar Client that installs, updates and starts the PvPClient jar for Minecraft 1.8.9. Success: a new user installs the launcher, signs in with Microsoft, presses Play, and is in game with correct Java, JVM arguments and mods, without touching a terminal; a returning user is in game in two clicks.

## Positioning
It launches a specific, performance-tuned 1.8.9 client (generational ZGC and fixed heap presets measured on Hypixel, LWJGL 3, Celeritas renderer, modular features) and exposes exactly those tuning knobs and modules as first-class controls. A generic launcher cannot ship the client's measured JVM profiles or its module switches as product features.

## Operating Context
- The game is the `pvpclient` Fabric (Ornithe) mod jar for Minecraft 1.8.9, built with Loom; its feature modules (`auth`, `core`, `gui`, `hud`, `network`, `performance`, `pvp`, `security`, `visual`) are bundled inside it via jar-in-jar.
- Required runtime: Java 21 or newer, Fabric Loader 0.20.1 or newer, legacy-lwjgl3 1.4.x. The client needs `--add-exports=jdk.naming.dns/com.sun.jndi.dns=ALL-UNNAMED`; the dev profile also uses `-XX:+UseZGC -XX:+ZGenerational`, fixed `-Xms/-Xmx`, `-XX:+AlwaysPreTouch`, `-XX:+DisableExplicitGC`, `-XX:ReservedCodeCacheSize=512m`, and an optional `-Dpvpclient.msaClientId=<id>`.
- The in-game `auth` module already implements Microsoft login (device code flow, then Xbox Live, XSTS and Minecraft services) with a refresh-token store, using the public Azure client ID in `mod/legacy/gradle.properties` (`msa_client_id`).

## Capabilities and Constraints
v1 scope, confirmed by the user:
- Microsoft login and multiple accounts.
- Play, plus Java settings: RAM, GC preset, free-form JVM arguments, automatic Java 21+ download, log console.
- Mods / modules: toggle PvPClient modules and add third-party mods from the launcher.
- Featured servers and a news / changelog panel.

Constraints and undecided facts:
- Public distribution means signed, self-updating launcher and client, release channels, and crash handling are in scope. Signing certificate and update host are not yet chosen.
- Whether module toggling means separate jars or a config file the client reads is undecided; today the modules ship as one jar-in-jar bundle.
- Supported operating systems beyond Windows and UI languages (Spanish and/or English) are undecided.
- Access tokens and refresh tokens must not be written to disk in plain text.

## Brand Commitments
Public name: "Orbit client" (chosen by the user on 2026-11-26; code ids, packages and folders stay `pvpclient`). Logo: a ring with a moon cut into its top right that also stands in for the "o" of the wordmark "orbit"; ring #F4F4F5 (or #09090B on light grounds), moon #818CF8 (#4F46E5 on light), app icon on a #18181B rounded tile, Geist SemiBold wordmark. The violet is only the logo; UI actions stay white. Images are drawn by `mod/legacy/modules/brand/tools/GenerateBrandAssets.java`; in-game the mark is `OrbitMark` (gui).

Standing visual preference (user, in their own words: "me gusta el estándar de la categoría"): the launcher follows the category convention, a dark launcher in the vein of Lunar Client (side or top navigation, a large Play action, rounded dark cards, one accent colour), executed at full craft. No themed visual world from another tradition. shadcn/ui is mandatory. Layout (user decision, 2026-11-26, replacing the earlier "Perfiles" layout): a sidebar with Play, News and Settings and the account at its foot. The launcher has no profiles; profiles live in the game (active modules, their settings and the HUD) and are saved automatically. Visual tokens must match the in-game GUI (`mod/common/gui/src/main/java/me/hazch/pvpclient/gui/render/Theme.java`, shadcn zinc dark, Geist and Geist Mono); the action colour is white, as in the game (the user rejected the first coral). No cards in the launcher (user decision): content is flat rows, hairlines and group headers.

Craft-bar products (user-confirmed): Lunar Client, Badlion Client, Modrinth App, Feather Client, Prism Launcher.

## Evidence on Hand
- Working game jar: `mod/legacy/build/libs/pvpclient-0.1.0+mc1.8.9.jar` (remapped to intermediary; may lag the working tree).
- Working Microsoft login code and tests under `mod/legacy/modules/auth`.
- No real server list, news feed, screenshots, skins or brand assets are available for the launcher: any such content in designs must be labeled synthetic and not presented as real.

## Product Principles
1. Time to game: Play is always one click away and never hidden behind setup.
2. Honest settings: every Java and module control maps to a real flag or file the client reads, with safe presets and no placebo toggles.
3. Fail legibly: a failed download, login or launch says what happened and the next step, with logs one click away.
4. The launcher stays out of the way: quiet when idle, light on RAM and CPU while the game runs.
5. Never hold a secret in the clear: tokens live in the OS credential store.

## Accessibility & Inclusion
Fully keyboard operable, visible focus, readable contrast on every state, and respect for reduced-motion. Spanish-speaking players are likely; language support is an open decision.
