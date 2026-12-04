import { cn } from "@/lib/utils";

/** The Orbit client mark: a ring with a moon cut into its top right (same geometry as the game's). */
export function OrbitMark({ className }: { readonly className?: string }) {
  return (
    <svg aria-hidden viewBox="-128 -128 256 256" className={cn("shrink-0", className)}>
      <circle r="88" fill="none" stroke="var(--foreground)" strokeWidth="28" />
      <circle cx="62" cy="-62" r="24" fill="#818cf8" stroke="var(--background)" strokeWidth="16" paintOrder="stroke" />
    </svg>
  );
}
