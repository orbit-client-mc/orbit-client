/**
 * What an author's description may do inside the launcher. It is untrusted HTML shown in a window
 * that can call the backend, so: an allowlist of tags and attributes (GitHub's, minus a little),
 * pictures only from Modrinth's file server, and no real links. The content policy in
 * `tauri.conf.json` stays as the second wall.
 */

import { defaultSchema, type Options as Schema } from "rehype-sanitize";

/** `source` would load a picture past the `img` rule; `picture` only exists to hold it. */
const LEFT_OUT = new Set(["source", "picture"]);

/** These would put an author's elements ahead of the launcher's, or give them a shortcut. */
const KEYBOARD_ATTRIBUTES = new Set<unknown>(["tabIndex", "accessKey"]);

export const DESCRIPTION_SCHEMA: Schema = {
  ...defaultSchema,
  tagNames: [...(defaultSchema.tagNames ?? []).filter((tag) => !LEFT_OUT.has(tag)), "center"],
  attributes: {
    ...defaultSchema.attributes,
    "*": (defaultSchema.attributes?.["*"] ?? []).filter((attribute) => !KEYBOARD_ATTRIBUTES.has(attribute)),
  },
  // These go with what is inside them; other unknown tags leave their text behind.
  strip: ["script", "style", "iframe", "noscript", "template"],
};

/** `url` parsed, when it is `https` on exactly `host` and carries no credentials. */
function httpsOn(url: string | undefined, host: string): URL | null {
  if (url === undefined || !URL.canParse(url)) return null;
  const parsed = new URL(url);
  const isOn = parsed.protocol === "https:" && parsed.host === host && parsed.username === "" && parsed.password === "";
  return isOn ? parsed : null;
}

export function isModrinthImage(url: string | undefined): boolean {
  return httpsOn(url, "cdn.modrinth.com") !== null;
}

/** No `%`, `:` or `\`, and no dot at either end: Windows would read those as a path. */
const PLAIN_SEGMENT = /^(?!\.)[A-Za-z0-9_+.-]*(?<!\.)$/;
const MAX_LINK_LENGTH = 2048;

/**
 * The address a link may open, rebuilt without its query and fragment; `null` when it is not a page
 * of modrinth.com. The backend applies the same rules again before opening anything
 * (`modrinth_link.rs`): this only decides what looks like a link.
 */
export function modrinthLink(url: string | undefined): string | null {
  const parsed = url !== undefined && url.length > MAX_LINK_LENGTH ? null : httpsOn(url, "modrinth.com");
  if (parsed === null || !parsed.pathname.split("/").every((segment) => PLAIN_SEGMENT.test(segment))) return null;
  return `https://modrinth.com${parsed.pathname}`;
}
