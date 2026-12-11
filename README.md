# Orbit client

Cliente de Minecraft para PvP, con su propio launcher. Funciones modulares, interfaz y HUD propios, y
optimizaciones de rendimiento medidas en partida.

## Qué hay aquí

| Carpeta | Qué es |
|---|---|
| `mod/` | El cliente de Minecraft (ver abajo). |
| `launcher/` | El launcher de escritorio: Tauri 2 (Rust) con React, TypeScript y shadcn/ui. Ver su [README](launcher/README.md). |
| `lang/` | Nombres y descripciones de los módulos por idioma. Se editan en GitHub y los clientes descargan los de `main`, así que esta carpeta no se mueve. Ver [`lang/1.8.9`](lang/1.8.9/README.md). |

Dentro de `mod/`:

| Carpeta | Qué es |
|---|---|
| `legacy/` | El cliente para **Minecraft 1.8.9** (Fabric sobre Ornithe), una build de Gradle. Cada módulo de `legacy/modules/` es su propio mod y todos van dentro del jar del cliente (jar-in-jar). |
| `modern/` | El cliente para **Minecraft 26.3** (Fabric), una build de Gradle aparte. Ver su [README](mod/modern/README.md). |
| `common/` | Código sin Minecraft, una build de Gradle que incluyen las dos versiones. Ver [Código compartido](#código-compartido). |
| `gradle/` | El catálogo de versiones que usan `legacy/` y `common/`. |
| `third_party/` | Código de terceros y nuestros parches sobre él. |
| `tools/` | Herramientas sueltas (por ejemplo, la firma de insignias). |

## Código compartido

En `mod/common/` no entra nada que importe Minecraft, Loom o LWJGL. Cada cliente mete en su jar los
proyectos que usa:

| Proyecto | Qué tiene | 1.8.9 | 26.3 |
|---|---|:-:|:-:|
| `core` | Configuración, idiomas, perfiles y el modelo de módulos | sí | sí |
| `gui` | La lógica de las pantallas que no dibuja con el juego | sí | sí |
| `diagnostics` | Benchmark y medidor A/B | sí | sí |
| `shaders` | Lectura y traducción de packs de shaders | sí | no |
| `cosmetics` | Capas e insignias firmadas | sí | no |
| `performance` | Culling, perfilador y cachés | sí | no |

Salvo `shaders`, los paquetes tienen el mismo nombre en `common/` y en el cliente. Lo que un cliente use de
`common/` tiene que ser `public`: javac no avisa si falta cuando el paquete está repartido entre dos jars.

`gradlew build`, tanto en `mod/legacy/` como en `mod/modern/`, también pasa los tests de `mod/common/`.

## Compilar

Necesitas **Java 21** para el cliente 1.8.9 y **JDK 25 o más nuevo** para ejecutar Gradle.

```powershell
cd mod\legacy
.\gradlew build          # jar del cliente 1.8.9 en mod/legacy/build/libs/
.\gradlew runClient      # cliente de desarrollo
```

El launcher necesita Rust estable, Node.js y pnpm. Desde la raíz del repositorio:

```powershell
cd launcher
pnpm install
pnpm tauri dev           # launcher de desarrollo
pnpm tauri build         # instalador NSIS
```

## Inicio de sesión de Microsoft

`mod/legacy/gradle.properties` trae `msa_client_id`, el ID público de la app de Azure con la que el cliente y el
launcher inician sesión. No es un secreto, pero identifica a este proyecto: si publicas un fork, registra
tu propia app de Azure y pon su ID.

## Publicar una versión

Haz push (o merge) a la rama `release`. GitHub Actions compila los dos jars y el instalador y los publica como
release; el launcher instalado descarga el jar nuevo la próxima vez que se pulse Jugar.

La versión sale sola: la de los archivos (`mod/legacy/gradle.properties`) mientras no tenga release, y después el siguiente
parche (0.1.2, 0.1.3…). Para empezar la 0.2.0, cambia la versión en `mod/legacy/gradle.properties`,
`mod/modern/gradle.properties`, `launcher/package.json`, `launcher/src-tauri/tauri.conf.json` y
`launcher/src-tauri/Cargo.toml`.

## Licencia

El código de Orbit client está bajo la [licencia MIT](LICENSE). Lo que se incluye de terceros conserva su
licencia:

- **Celeritas** (renderizador de terreno), LGPL-3.0: va como jar aparte dentro del cliente; el parche que le
  aplicamos y cómo reconstruirlo están en [`mod/third_party/celeritas`](mod/third_party/celeritas/README.md).
- **Geist** y **Geist Mono** (fuentes), SIL Open Font License 1.1: ver
  [`OFL.txt`](mod/legacy/modules/gui/src/main/resources/assets/pvpclient-gui/font/OFL.txt).

Orbit client no está afiliado a Mojang Studios ni a Microsoft. Minecraft es una marca de Mojang AB.
