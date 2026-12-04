import type { Channel, ProjectKind, ProjectPage, ProjectVersion } from "./content";
import type { ContentApi } from "./content-api";
import type { ModsError } from "./mods";

/**
 * DEV ONLY: a stand-in for the backend in `pnpm dev` without Tauri.
 *
 *   ?content=offline   pages and versions fail as if there were no network
 *   ?content=none      no project has a version to install
 *   ?content=bomb      a description that keeps the parser busy for most of a minute
 */

const PACK_IDS = new Set(["1KVo5zza", "BYfVnHa7", "5FFgwNNP"]);
const TITLES: Readonly<Record<string, string>> = {
  AANobbMI: "Sodium",
  mOgUt4GM: "Mod Menu",
  w7ThoJFB: "Zoomify",
  "9s6osm5g": "Cloth Config API",
  P7dR8mSH: "Fabric API",
  "1KVo5zza": "Fabulously Optimized",
  BYfVnHa7: "Simply Optimized",
  "5FFgwNNP": "Cobblemon Official",
};

const BODY = `## Qué es

Un proyecto **de prueba** con el formato que usan los autores.

<center><img src="https://cdn.modrinth.com/data/missing.png" alt="logo" width="64"></center>

![banner](https://i.example.test/banner.png)

- Más fotogramas
- Menos tirones

| Opción | Valor |
|---|---|
| Distancia | 16 |

\`\`\`
-Xmx4G
\`\`\`

[Su página en Modrinth](https://modrinth.com/mod/sodium) y [una web de fuera](https://example.test/wiki).

<details><summary>Preguntas</summary>Respuestas.</details>

<script>document.body.textContent = "esto no se ejecuta"</script>
<iframe src="https://example.test"></iframe>`;

const picture = (hue: number) =>
  `data:image/svg+xml,${encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" width="640" height="360"><rect width="640" height="360" fill="hsl(${hue} 30% 22%)"/></svg>`,
  )}`;

const version = (
  id: string,
  number: string,
  channel: Channel,
  minecraft: string[],
  published: string,
  downloads: number,
): ProjectVersion => ({ id, number, name: `${number} para ${minecraft.join(", ")}`, channel, minecraft, published, downloads });

const VERSIONS: readonly ProjectVersion[] = [
  version("v5", "0.10.0-beta.1", "beta", ["26.1.2"], "2026-11-25T10:00:00Z", 12_400),
  version("v4", "0.9.2", "release", ["26.1.2"], "2026-11-02T10:00:00Z", 1_840_000),
  version("v3", "0.9.1", "release", ["26.1.2"], "2026-09-14T10:00:00Z", 920_000),
  version("v2", "0.8.15-beta.2", "beta", ["1.21.11"], "2026-08-30T10:00:00Z", 55_300),
  version("v1", "0.8.14", "release", ["1.21.11"], "2026-07-01T10:00:00Z", 2_300_000),
  version("v0", "0.7.4", "release", ["1.20", "1.20.1"], "2025-12-01T10:00:00Z", 3_100_000),
  version("v00", "0.4.1", "release", ["1.16.5"], "2025-01-10T10:00:00Z", 640_000),
];

export function createFakeContentApi(params: URLSearchParams): ContentApi {
  const scenario = params.get("content") ?? "ok";
  const wait = () => new Promise((resolve) => setTimeout(resolve, 350));
  const offline = () => Promise.reject({ kind: "network", message: "offline" } satisfies ModsError);

  return {
    page: async (projectId) => {
      await wait();
      if (scenario === "offline") return offline();
      const kind: ProjectKind = PACK_IDS.has(projectId) ? "modpack" : "mod";
      return {
        projectId,
        kind,
        title: TITLES[projectId] ?? projectId,
        description: "Un resumen corto, mostrado como texto.",
        body: scenario === "bomb" ? "a**".repeat(33_000) : BODY,
        iconUrl: null,
        downloads: 257_525_711,
        followers: 48_200,
        categories: ["optimization", "utility"],
        license: "LGPL-3.0",
        published: "2021-01-03T00:53:34Z",
        updated: "2026-11-25T00:08:28Z",
        gallery: [200, 140, 20].map((hue, index) => ({
          url: picture(hue),
          fullUrl: picture(hue),
          title: `Captura ${index + 1}`,
          description: index === 0 ? "Con su explicación." : null,
        })),
      } satisfies ProjectPage;
    },
    versions: async () => {
      await wait();
      if (scenario === "offline") return offline();
      return scenario === "none" ? [] : [...VERSIONS];
    },
    openLink: async (url) => {
      window.open(url, "_blank", "noopener");
    },
  };
}
