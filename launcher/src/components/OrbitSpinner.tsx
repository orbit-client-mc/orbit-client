import { useId } from "react";
import { cn } from "@/lib/utils";

interface OrbitSpinnerProps {
  readonly className?: string;
  /** "light" on white grounds (the Play button): a darker moon that still reads there. */
  readonly tone?: "dark" | "light";
}

/**
 * The loading spinner: the Orbit client mark turning, so the moon orbits the ring. The ring takes the text
 * colour; the gap around the moon is cut with a mask, so it works on any ground. Same geometry as the game's
 * `OrbitMark`. With reduced motion it pulses instead of turning.
 */
export function OrbitSpinner({ className, tone = "dark" }: OrbitSpinnerProps) {
  const maskId = `orbit-gap-${useId().replace(/:/g, "")}`;
  return (
    <svg
      aria-hidden
      viewBox="-128 -128 256 256"
      className={cn(
        "size-4 shrink-0 animate-[spin_1.4s_linear_infinite] motion-reduce:animate-pulse",
        className,
      )}
    >
      <mask id={maskId}>
        <rect x="-128" y="-128" width="256" height="256" fill="white" />
        <circle cx="62" cy="-62" r="44" fill="black" />
      </mask>
      <circle r="88" fill="none" stroke="currentColor" strokeWidth="36" mask={`url(#${maskId})`} />
      <circle cx="62" cy="-62" r="32" fill={tone === "light" ? "#4f46e5" : "#818cf8"} />
    </svg>
  );
}
