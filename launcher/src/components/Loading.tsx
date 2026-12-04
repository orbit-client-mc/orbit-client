import { OrbitSpinner } from "./OrbitSpinner";

export function Loading({ label }: { readonly label: string }) {
  return (
    <p className="flex items-center gap-2 py-4 text-sm text-muted-foreground">
      <OrbitSpinner />
      {label}
    </p>
  );
}
