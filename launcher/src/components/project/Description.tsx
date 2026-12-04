import type { Root } from "hast";
import { type Components, toJsxRuntime } from "hast-util-to-jsx-runtime";
import { Component, memo, type ReactNode, useEffect, useState } from "react";
import { Fragment, jsx, jsxs } from "react/jsx-runtime";
import { Loading } from "@/components/Loading";
import { isModrinthImage, modrinthLink } from "@/lib/description-policy";
import { parseWithDeadline } from "@/lib/parse-in-worker";

interface DescriptionProps {
  /** The author's Markdown and HTML. */
  readonly body: string;
  /** Only ever called with a Modrinth address. */
  readonly onOpenLink: (url: string) => void;
}

const createParser = () =>
  new Worker(new URL("../../lib/description.worker.ts", import.meta.url), { type: "module" });

/** `undefined` while it is being parsed; `null` when it cannot be shown formatted. */
function useParsedDescription(body: string): Root | null | undefined {
  const [answer, setAnswer] = useState<{ readonly body: string; readonly tree: Root | null } | null>(null);
  useEffect(() => parseWithDeadline(body, createParser, (tree) => setAnswer({ body, tree })), [body]);
  return answer?.body === body ? answer.tree : undefined;
}

/** A project's long description, filtered. See `lib/description-policy` for what is allowed. */
export const Description = memo(function Description({ body, onOpenLink }: DescriptionProps) {
  const tree = useParsedDescription(body);
  if (tree === undefined) return <Loading label="Preparando la descripción…" />;
  const plain = <PlainDescription body={body} />;
  if (tree === null) return plain;
  return (
    <DrawingBoundary key={body} fallback={plain}>
      <DescriptionTree tree={tree} onOpenLink={onOpenLink} />
    </DrawingBoundary>
  );
});

function PlainDescription({ body }: { readonly body: string }) {
  return (
    <div className="description select-text">
      <p className="text-xs text-muted-foreground">
        No se pudo dar formato a esta descripción: se muestra como texto.
      </p>
      <p className="whitespace-pre-wrap">{body}</p>
    </div>
  );
}

interface BoundaryProps {
  readonly fallback: ReactNode;
  readonly children: ReactNode;
}

/** Without one, a failure while drawing an author's page would empty the whole window. */
class DrawingBoundary extends Component<BoundaryProps, { readonly hasFailed: boolean }> {
  state = { hasFailed: false };

  static getDerivedStateFromError() {
    return { hasFailed: true };
  }

  render() {
    return this.state.hasFailed ? this.props.fallback : this.props.children;
  }
}

interface DescriptionTreeProps {
  /** What `lib/description-tree` filtered; nothing else may be drawn here. */
  readonly tree: Root;
  readonly onOpenLink: (url: string) => void;
}

export function DescriptionTree({ tree, onOpenLink }: DescriptionTreeProps) {
  const components: Partial<Components> = {
    // No `<a>` is ever made: following one would take the whole window away.
    a: ({ href, children }) => {
      const page = modrinthLink(href);
      if (page !== null) {
        return (
          <button type="button" className="md-link" title={page} onClick={() => onOpenLink(page)}>
            {children}
          </button>
        );
      }
      return (
        <span className="md-outside-link" title={href}>
          {children}
        </span>
      );
    },
    img: ({ src, alt, title, width, height }) => {
      const url = typeof src === "string" ? src : undefined;
      if (!isModrinthImage(url)) {
        return <span className="md-outside-image">Imagen externa{alt ? `: ${alt}` : ""}</span>;
      }
      return (
        <img
          src={url}
          alt={alt ?? ""}
          title={title}
          width={width}
          height={height}
          loading="lazy"
          referrerPolicy="no-referrer"
        />
      );
    },
  };
  return (
    <div className="description select-text">
      {toJsxRuntime(tree, { Fragment, jsx, jsxs, components, ignoreInvalidStyle: true })}
    </div>
  );
}
