/**
 * An author's Markdown and HTML, read and filtered into a tree. It runs in a worker: some inputs
 * make the parser take minutes or overflow its stack, and neither may reach the window.
 */

import type { Root, RootContent } from "hast";
import rehypeRaw from "rehype-raw";
import rehypeSanitize from "rehype-sanitize";
import remarkGfm from "remark-gfm";
import remarkParse from "remark-parse";
import remarkRehype from "remark-rehype";
import { unified } from "unified";
import { DESCRIPTION_SCHEMA } from "./description-policy";

/** Far past the longest real pages, and few enough to draw at once. */
const MAX_NODES = 20_000;
const MAX_DEPTH = 100;
/** Widest line, in `|`, times lines: a table's short rows are filled to the width of its header. */
const MAX_TABLE_COST = 100_000;

/** Whether parsing could use up the memory before anything has time to stop it. */
export function isTooCostly(body: string): boolean {
  const lines = body.split("\n");
  const widest = lines.reduce((most, line) => Math.max(most, line.split("|").length - 1), 0);
  return widest * lines.length > MAX_TABLE_COST;
}

/** Counted without recursion, since depth is one of the things being limited. */
function isDrawable(root: Root): boolean {
  const pending: { readonly node: Root | RootContent; readonly depth: number }[] = [{ node: root, depth: 0 }];
  let count = 0;
  for (let next = pending.pop(); next !== undefined; next = pending.pop()) {
    count += 1;
    if (count > MAX_NODES || next.depth > MAX_DEPTH) return false;
    if ("children" in next.node) {
      for (const child of next.node.children) pending.push({ node: child, depth: next.depth + 1 });
    }
  }
  return true;
}

const processor = unified()
  .use(remarkParse)
  .use(remarkGfm)
  .use(remarkRehype, { allowDangerousHtml: true })
  // The order matters: the author's HTML is read first, and then filtered.
  .use(rehypeRaw)
  .use(rehypeSanitize, DESCRIPTION_SCHEMA);

/** The filtered tree; `null` when the page cannot be shown formatted. */
export function parseDescription(body: string): Root | null {
  if (isTooCostly(body)) return null;
  try {
    const tree = processor.runSync(processor.parse(body)) as Root;
    return isDrawable(tree) ? tree : null;
  } catch {
    // A stack overflow on absurd nesting. The caller shows the text unformatted and says so.
    return null;
  }
}
