# Launcher de Orbit client

Launcher de escritorio para Windows: instala Java y el cliente, inicia sesión con Microsoft y arranca el
juego, opcionalmente aislado en un AppContainer. Tauri 2 (Rust) con React, TypeScript, Tailwind y shadcn/ui.

## Desarrollo

```powershell
pnpm install
pnpm tauri dev
```

## De dónde sale el cliente 1.8.9

- **`pnpm tauri dev`** (build de depuración) o **`PVPCLIENT_PROJECT_DIR`**: inicia el jar de `mod/legacy/build/libs`
  con las dependencias que Loom ya resolvió. Antes hay que ejecutar `.\gradlew remapJar` en `mod/legacy/`.
- **El instalador** (build de release, sin la variable): descarga el jar de la última release de GitHub y
  las dependencias que fija `src-tauri/src/game/sources/pack-1.8.9.json`.

Si cambian las dependencias del 1.8.9 (loader, OSL, legacy-lwjgl3…), vuelve a generar esa lista desde la
raíz del repositorio:

```powershell
cd mod\legacy
.\gradlew :configureClientLaunch
cd ..\..
python launcher/scripts/pin_1_8_9.py
```

## Pruebas

```powershell
pnpm test                 # frontend (vitest)
pnpm exec tsc --noEmit
cd src-tauri
cargo test                # backend
cargo clippy --all-targets -- -D warnings
```

`cargo test --test game_real_launch -- --ignored --nocapture` abre un juego real (sin conexión, en una
carpeta temporal) durante unos segundos.

## Instalador

```powershell
pnpm tauri build
```

Genera `src-tauri/target/release/bundle/nsis/Orbit client_<versión>_x64-setup.exe`. Al desinstalar,
el instalador quita los permisos que dio el aislamiento del juego.
