---
version: 1
slug: "launcher"
primary_target: "launcher"
related_targets: []
---

# Surface brief: launcher (PvPClient desktop launcher)

Scope and mode: Operate. The whole launcher app (Tauri window, shadcn/ui), starting with the profile screen.

Audience, job, task: Minecraft 1.8.9 PvP players who open the launcher to press Play, and sometimes to switch account or profile, change Java settings, or toggle client features. Public distribution.

Proof and content: real feature names and descriptions from the in-game GUI (Interpolación adaptativa, Perfilador, Culling de entidades, VSync adaptativo, Nubes en caché, Nametags por lotes, Texto por lotes, Quitar retraso de golpe, Raw input). Servers, news dates and boot timings are synthetic until real sources exist.

Constraints: shadcn/ui components only for controls; tokens identical to the in-game GUI (`mod/common/gui/.../Theme.java`); Geist and Geist Mono; Spanish copy; keyboard operable; reduced motion respected. No cards anywhere in the launcher (user decision): no bordered boxes grouping content, no card grids; structure comes from rows, hairlines, group headers and whitespace.

Chosen direction: the category standard (dark launcher in the vein of Lunar Client), layout "Perfiles", colourway "Blanco, como el juego". The user took the standing exit on purpose; convention is the commitment, executed at full craft. Craft bar: Lunar Client, Badlion Client, Modrinth App, Feather Client, Prism Launcher.

Memorable moment: the launcher reads as the same product as the in-game GUI through shared tokens and type alone, with no card grid: the user ruled cards out of the launcher ("las tarjetas no son necesarias"). Features and settings are flat rows with hairline separators.

Unresolved decisions: launcher name and logo; languages beyond Spanish; operating systems beyond Windows; empty, offline, error and first-run states.

## Direction contract

THESIS: A dark launcher where the profile is the unit: pick a profile on the left, see its state and one primary Play on the right. It refuses the loud gaming-launcher look (neon accents, glow, hero artwork) and the generic settings page.

OWN-WORLD: shadcn zinc dark, the same tokens as the game GUI: background #09090B, card #0C0C0E, muted #18181B, border #27272A, foreground #FAFAFA, muted text #A1A1AA, primary #FAFAFA on #09090B. Amber #FBBF24 with border #78350F only for advantages and warnings. 10px control radius, 1px hairlines, no cards, no shadows, white switches with a dark thumb, pill tags, Geist with Geist Mono for keys and numbers.

STORY: The player sees which profile is active and that it is ready, presses Play in one click, and trusts the settings because each one maps to something the client really does.

FIRST VIEWPORT: 288px sidebar: logo and name, profile list as plain rows with a status dot (Principal active, muted fill), a "+ Nuevo perfil" text row, account at the bottom. Right pane: name and version line, white Play button top right (48px high); segmented tabs Resumen, Módulos 32, Java, Registros with a search field and Ctrl K; below, two columns with no cards or boxes: a flat list of features grouped under mono group headers (Red, Rendimiento, PvP) where each row is title, one-line description, optional tag and a switch, separated by 1px hairlines; and a 300px key-value column (Memoria, Recolector, Java, Canal, Módulos activos) ending in a ready status line.

FORM: category standard, layout Perfiles without cards (reference sketch pf-flat), colourway pf-white; seed key 572afd92.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
