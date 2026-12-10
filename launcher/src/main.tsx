import React from "react";
import ReactDOM from "react-dom/client";
import App from "./App";
import { resolveAuthApi } from "./lib/auth-api";
import { resolveContentApi } from "./lib/content-api";
import { resolveGameApi } from "./lib/game-api";
import { resolveImportApi } from "./lib/import-api";
import { resolveModsApi } from "./lib/mods-api";
import { resolvePacksApi } from "./lib/packs-api";
import { loadSettings, resolveSettingsApi } from "./lib/settings-api";
import { resolveUpdateApi } from "./lib/update-api";
import { resolveVersionsApi } from "./lib/versions-api";
import "./index.css";

const root = ReactDOM.createRoot(document.getElementById("root") as HTMLElement);

const settings = resolveSettingsApi().then(async (api) => ({ api, saved: await loadSettings(api) }));

const apis = Promise.all([
  resolveAuthApi(),
  resolveGameApi(),
  resolveImportApi(),
  resolveModsApi(),
  resolvePacksApi(),
  resolveContentApi(),
  resolveVersionsApi(),
  resolveUpdateApi(),
]);

Promise.all([apis, settings]).then(
  ([[authApi, gameApi, importApi, modsApi, packsApi, contentApi, versionsApi, updateApi], { api, saved }]) => {
    root.render(
      <React.StrictMode>
        <App
          authApi={authApi}
          contentApi={contentApi}
          versionsApi={versionsApi}
          updateApi={updateApi}
          gameApi={gameApi}
          importApi={importApi}
          modsApi={modsApi}
          packsApi={packsApi}
          settingsApi={api}
          savedSettings={saved}
        />
      </React.StrictMode>,
    );
  },
);
