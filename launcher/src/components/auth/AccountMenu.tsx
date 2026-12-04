import { ChevronsUpDown, LogOut, Plus, UserRound } from "lucide-react";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { accountSubtitle } from "@/lib/account-label";
import type { AuthState } from "@/lib/auth-state";
import type { AccountEntry } from "@/lib/auth-types";
import { cn } from "@/lib/utils";

interface AccountMenuProps {
  readonly state: AuthState;
  readonly account: AccountEntry | null;
  readonly onSelect: (uuid: string) => void;
  readonly onRemove: (uuid: string) => void;
  readonly onAdd: () => void;
}

/** The account row at the foot of the sidebar: who is signed in, and the way to switch, add or remove. */
export function AccountMenu({ state, account, onSelect, onRemove, onAdd }: AccountMenuProps) {
  if (account === null) {
    return (
      <button type="button" onClick={onAdd} className={ROW}>
        <Avatar>
          <UserRound className="size-4" aria-hidden />
        </Avatar>
        <span className="min-w-0 leading-tight">
          <span className="block truncate text-sm font-medium">Sin cuenta</span>
          <span className="block text-xs text-muted-foreground">Iniciar sesión</span>
        </span>
      </button>
    );
  }

  const subtitle = accountSubtitle(account, state.accountError);
  return (
    <DropdownMenu>
      <DropdownMenuTrigger className={ROW} aria-label={`Cuenta: ${account.username}. Cambiar de cuenta`}>
        <Avatar>{account.username.slice(0, 1).toUpperCase()}</Avatar>
        <span className="min-w-0 flex-1 text-left leading-tight">
          <span className="block truncate text-sm font-medium">{account.username}</span>
          <span className={cn("block truncate text-xs", account.needsSignIn ? "text-warning" : "text-muted-foreground")}>
            {subtitle}
          </span>
        </span>
        <ChevronsUpDown className="size-4 shrink-0 text-muted-foreground" aria-hidden />
      </DropdownMenuTrigger>
      <DropdownMenuContent side="top" align="start" className="w-64">
        <DropdownMenuLabel>Cuentas</DropdownMenuLabel>
        <DropdownMenuRadioGroup value={account.uuid} onValueChange={onSelect}>
          {state.accounts.map((entry) => (
            <DropdownMenuRadioItem key={entry.uuid} value={entry.uuid}>
              <span className="truncate">{entry.username}</span>
              {entry.needsSignIn ? <span className="ml-auto pl-2 text-xs text-warning">Volver a iniciar</span> : null}
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
        <DropdownMenuSeparator />
        <DropdownMenuItem onSelect={onAdd}>
          <Plus aria-hidden />
          Añadir cuenta
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={() => onRemove(account.uuid)}>
          <LogOut aria-hidden />
          Cerrar sesión de {account.username}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

const ROW =
  "flex w-full items-center gap-2.5 rounded-[10px] px-2 py-2 text-left transition-colors hover:bg-muted/60 focus-visible:ring-2 focus-visible:ring-ring/60 focus-visible:outline-none";

function Avatar({ children }: { readonly children: React.ReactNode }) {
  return (
    <span
      aria-hidden
      className="grid size-8 shrink-0 place-items-center rounded-full bg-secondary text-sm font-semibold text-secondary-foreground"
    >
      {children}
    </span>
  );
}
