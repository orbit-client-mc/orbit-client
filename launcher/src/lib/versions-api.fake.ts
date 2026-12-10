import { FALLBACK_VERSIONS, type VersionsApi } from "./versions-api";

/** Fabric's stable versions as it listed them on 2026-11-28. */
const VERSIONS: readonly string[] = [
  "26.3", "26.2", "26.1.2", "26.1.1", "26.1", "1.21.11", "1.21.10", "1.21.9", "1.21.8", "1.21.7",
  "1.21.6", "1.21.5", "1.21.4", "1.21.3", "1.21.2", "1.21.1", "1.21", "1.20.6", "1.20.5", "1.20.4",
  "1.20.3", "1.20.2", "1.20.1", "1.20", "1.19.4", "1.19.3", "1.19.2", "1.19.1", "1.19", "1.18.2",
  "1.18.1", "1.18", "1.17.1", "1.17", "1.16.5", "1.16.4", "1.16.3", "1.16.2", "1.16.1", "1.16",
  "1.15.2", "1.15.1", "1.15", "1.14.4", "1.14.3", "1.14.2", "1.14.1", "1.14",
];

/** `?versions=offline` is a launcher that never had a network. */
export function createFakeVersionsApi(params: URLSearchParams): VersionsApi {
  const isOffline = params.get("versions") === "offline";
  return { list: async () => (isOffline ? FALLBACK_VERSIONS : { versions: VERSIONS, isComplete: true }) };
}
