import type { ImportApi } from "./import-api";
import type { ImportScan } from "./import-types";

/** DEV ONLY: a scripted stand-in for the Rust backend, so the screen can be used in a browser. */

const MINECRAFT_DIR = "C:\\Users\\jugador\\AppData\\Roaming\\.minecraft";
const DELAY_MS = 600;

const SCAN: ImportScan = {
  sources: [
    {
      id: "vanilla",
      kind: "vanilla",
      name: ".minecraft",
      folder: MINECRAFT_DIR,
      usedBy: ["badlion", "lunar", "feather"],
      hasSettings: true,
      servers: 31,
      resourcePacks: [
        { name: "! §bIce §7[32x].zip", bytes: 4_200_000, installed: true },
        { name: "!  Purple Foray [16x].zip", bytes: 900_000, installed: false },
        { name: "RP_Final_Paradox_v1.0.17.zip", bytes: 61_000_000, installed: false },
      ],
    },
    {
      id: "prism:Practice",
      kind: "prism",
      name: "Practice",
      folder: "C:\\Users\\jugador\\AppData\\Roaming\\PrismLauncher\\instances\\Practice\\.minecraft",
      usedBy: [],
      hasSettings: false,
      servers: 4,
      resourcePacks: [],
    },
  ],
  withoutFiles: ["modrinth", "curseForge"],
};

const wait = () => new Promise<void>((resolve) => setTimeout(resolve, DELAY_MS));

export function createFakeImportApi(): ImportApi {
  return {
    scan: async () => {
      await wait();
      return SCAN;
    },
    run: async (_sourceId, selection) => {
      await wait();
      return {
        controlsImported: selection.controls,
        optionsImported: selection.options,
        selectedPacksApplied: false,
        serversAdded: selection.servers ? 12 : 0,
        packsCopied: selection.resourcePacks.length,
        packsSkipped: 0,
        backupDir: "C:\\Users\\jugador\\AppData\\Roaming\\PvPClient\\instances\\default\\.pvpclient\\backups\\import-1",
      };
    },
  };
}
