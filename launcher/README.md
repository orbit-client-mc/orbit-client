# Launcher de Orbit client

Launcher de escritorio para Windows: instala Java y el cliente, inicia sesión con Microsoft y arranca el
juego, opcionalmente aislado en un AppContainer. Tauri 2 (Rust) con React, TypeScript, Tailwind y shadcn/ui.

## Desarrollo

```powershell
pnpm install
pnpm tauri dev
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
