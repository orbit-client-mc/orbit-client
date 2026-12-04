import { ChevronLeft, ChevronRight } from "lucide-react";
import { useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogTitle } from "@/components/ui/dialog";
import type { GalleryImage } from "@/lib/content";

/** The project's screenshots: small ones to look over, one at a time at full size. */
export function Gallery({ images }: { readonly images: readonly GalleryImage[] }) {
  const [open, setOpen] = useState<number | null>(null);
  // The dialog has no trigger of its own to give the keyboard back to.
  const opener = useRef<HTMLButtonElement | null>(null);
  if (images.length === 0) {
    return <p className="py-6 text-sm text-muted-foreground">Este proyecto no tiene capturas.</p>;
  }
  const shown = open === null ? null : images[open];
  const step = (by: number) => setOpen((index) => (index === null ? null : (index + by + images.length) % images.length));
  return (
    <>
      <ul className="grid grid-cols-2 gap-3 py-3 xl:grid-cols-3">
        {images.map((image, index) => (
          <li key={image.url}>
            <button
              type="button"
              onClick={(event) => {
                opener.current = event.currentTarget;
                setOpen(index);
              }}
              className="block w-full rounded-lg text-left outline-none focus-visible:ring-2 focus-visible:ring-ring/60"
            >
              <img
                src={image.url}
                alt={image.title ?? `Captura ${index + 1}`}
                loading="lazy"
                referrerPolicy="no-referrer"
                className="aspect-video w-full rounded-lg border border-border bg-muted object-cover transition-opacity hover:opacity-85"
              />
              {image.title !== null && (
                <span className="mt-1 block truncate text-xs text-muted-foreground">{image.title}</span>
              )}
            </button>
          </li>
        ))}
      </ul>
      {shown !== null && (
        <Dialog open onOpenChange={(isOpen) => !isOpen && setOpen(null)}>
          <DialogContent
            className="gap-2 sm:max-w-4xl"
            onCloseAutoFocus={(event) => {
              event.preventDefault();
              opener.current?.focus();
            }}
            onKeyDown={(event) => {
              if (event.key === "ArrowLeft") step(-1);
              if (event.key === "ArrowRight") step(1);
            }}
          >
            <DialogTitle className="truncate pr-8">{shown.title ?? `Captura ${(open ?? 0) + 1}`}</DialogTitle>
            <DialogDescription className={shown.description === null ? "sr-only" : undefined}>
              {shown.description ?? "Captura del proyecto"}
            </DialogDescription>
            <img
              src={shown.fullUrl}
              alt=""
              referrerPolicy="no-referrer"
              className="max-h-[65vh] w-full rounded-lg bg-muted object-contain"
            />
            {images.length > 1 && (
              <div className="flex items-center justify-center gap-3">
                <Button variant="ghost" size="icon" aria-label="Captura anterior" onClick={() => step(-1)}>
                  <ChevronLeft aria-hidden />
                </Button>
                <span className="text-xs text-muted-foreground" data-tabular>
                  {(open ?? 0) + 1} de {images.length}
                </span>
                <Button variant="ghost" size="icon" aria-label="Captura siguiente" onClick={() => step(1)}>
                  <ChevronRight aria-hidden />
                </Button>
              </div>
            )}
          </DialogContent>
        </Dialog>
      )}
    </>
  );
}
