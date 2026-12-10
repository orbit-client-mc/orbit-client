import { checkedFailure, checkedUpdate, type UpdateApi } from "./update-api";

const DOWNLOAD_MS = 1500;

/**
 * `?update=0.2.0` is a launcher with 0.2.0 released after it; without it, the newest one.
 * `&updateFails=gameOpen|declined|failed` is how installing it ends; a browser cannot really do it.
 */
export function createFakeUpdateApi(params: URLSearchParams): UpdateApi {
  const newer = checkedUpdate(params.get("update"));
  const failure = checkedFailure({ kind: params.get("updateFails") });
  return {
    check: async () => newer,
    install: () => new Promise((resolve) => setTimeout(() => resolve(failure), DOWNLOAD_MS)),
    openDownload: async () => {
      console.info("would open the newest release's page");
    },
  };
}
