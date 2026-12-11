# Celeritas (bundled)

Terrain renderer replacement (Sodium/Embeddium lineage) by embeddedt.
License: **LGPL-3.0** (see `COPYING.LESSER`). It ships as its own mod jar inside the PvPClient jar
(jar-in-jar), so PvPClient's own code is not affected by the LGPL; our changes to Celeritas are
published here as required.

- Upstream: https://git.taumc.org/embeddedt/celeritas
- Commit: `f4c050b44493b827b8ec5569f6c7d2927509a350` (2026-11-23, 2.6.0-dev)
- Binary: `mod/legacy/libs/maven/me/hazch/pvpclient/vendored/celeritas/2.6.0-dev+pvpclient-mc1.8.9/` (a Maven
  layout, `me.hazch.pvpclient.vendored:celeritas`, so Loom can nest it; fastutil is nested separately)

## Our patch (`pvpclient-gen2.patch`)

Upstream builds 1.8.9 against Ornithe intermediary gen1 / Feather 28. PvPClient runs on **gen2 /
Feather 2**, where a gen1 jar does not load. The patch only ports names:

- `ornithe/build.gradle.kts`: 1.8.9 uses `setIntermediaryGeneration(2)` and Feather build 2.
- Imports `com.mojang.blaze3d.*` → `net.minecraft.client.render.*` (BufferBuilder, MemoryTracker,
  Lighting, DefaultVertexFormat).
- Members: `Entity.prevTickX/Y/Z` → `prevX/Y/Z`, `Block.isOpaqueCube` → `isOpaque`,
  `BlockRenderDispatcher.tessellate` → `render`, `EntityRenderDispatcher.renderSecondPass` → `render`,
  `WorldRenderer.viewDistance` → `lastViewDistance`, `globalEntityCount` → `renderedEntityCount`,
  `FrustumCuller.x/y/z` → `offsetX/Y/Z`, `WorldChunk.hasEntities` → `lastSaveHadEntities`,
  chunk caches `generateChunk` → `loadChunk` (server inner call `loadChunk` → `loadChunkFromStorage`).

## Rebuild

```
git clone https://git.taumc.org/embeddedt/celeritas.git && cd celeritas
git checkout f4c050b44493b827b8ec5569f6c7d2927509a350
git apply ../PvPClient/mod/third_party/celeritas/pvpclient-gen2.patch
./gradlew -Pceleritas_target_versions=1.8.9 :ornithe:1.8.9:packageJar
# -> build/libs/2.6.0-dev/celeritas-fabriclike-mc8.9-2.6.0-dev.jar
```

Copy that jar over `celeritas-2.6.0-dev+pvpclient-mc1.8.9.jar` in the Maven folder above (bump the
version in `mod/gradle/libs.versions.toml` and the folder/pom names if the build changes).

The build must report no `Cannot remap ...` warnings: those are mixin targets still using gen1 names
and crash the game on start.
