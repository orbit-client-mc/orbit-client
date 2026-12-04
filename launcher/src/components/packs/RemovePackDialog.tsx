import { useState } from "react";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import type { PacksController } from "@/hooks/use-packs";
import { describePackError, packName, type PackSummary } from "@/lib/packs";

interface RemovePackDialogProps {
  readonly pack: PackSummary;
  readonly controller: PacksController;
  /** Called as soon as the pack is gone, while the dialog may still be saying where things went. */
  readonly onRemoved: (id: string) => void;
  readonly onClose: () => void;
}

type Step =
  | { readonly state: "asking"; readonly error: string | null }
  | { readonly state: "removing" }
  | { readonly state: "kept"; readonly keptDir: string; readonly openError: string | null };

/** Asks before removing, and says where the worlds and screenshots went. */
export function RemovePackDialog({ pack, controller, onRemoved, onClose }: RemovePackDialogProps) {
  const [step, setStep] = useState<Step>({ state: "asking", error: null });
  const name = packName(pack);
  const isRemoving = step.state === "removing";

  function remove() {
    setStep({ state: "removing" });
    controller.remove(pack.id).then(
      ({ keptDir }) => {
        onRemoved(pack.id);
        if (keptDir === null) onClose();
        else setStep({ state: "kept", keptDir, openError: null });
      },
      (error: unknown) => setStep({ state: "asking", error: describePackError(error) }),
    );
  }

  function openKept(keptDir: string) {
    controller.openKept().catch((error: unknown) => {
      setStep({ state: "kept", keptDir, openError: describePackError(error) });
    });
  }

  return (
    <Dialog open onOpenChange={(isOpen) => !isOpen && !isRemoving && onClose()}>
      <DialogContent showCloseButton={false} className="sm:max-w-md">
        {step.state === "kept" ? (
          <>
            <DialogHeader>
              <DialogTitle>Modpack quitado</DialogTitle>
              <DialogDescription className="break-all select-text">
                Tus mundos y capturas están en {step.keptDir}
              </DialogDescription>
            </DialogHeader>
            {step.openError !== null && <p className="text-sm text-destructive">{step.openError}</p>}
            <DialogFooter>
              <Button variant="outline" onClick={() => openKept(step.keptDir)}>
                Abrir carpeta
              </Button>
              <Button onClick={onClose}>Cerrar</Button>
            </DialogFooter>
          </>
        ) : (
          <>
            <DialogHeader>
              <DialogTitle>¿Quitar «{name}»?</DialogTitle>
              <DialogDescription>
                Se borrará su carpeta: mods, configuración y todo lo que hayas añadido. Si tiene mundos o capturas, se
                guardan aparte y se te dirá dónde.
              </DialogDescription>
            </DialogHeader>
            {step.state === "asking" && step.error !== null && (
              <p role="alert" className="text-sm text-destructive">
                {step.error}
              </p>
            )}
            <DialogFooter>
              <Button variant="outline" disabled={isRemoving} onClick={onClose}>
                Cancelar
              </Button>
              <Button variant="destructive" disabled={isRemoving} onClick={remove}>
                {isRemoving ? "Quitando…" : "Quitar"}
              </Button>
            </DialogFooter>
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}
