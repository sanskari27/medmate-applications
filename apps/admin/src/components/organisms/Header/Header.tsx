import type { Ref } from "react";
import { Button } from "@medmate/ui";
import { IconMenu } from "@/components/atoms/Icon";

/** Only on a narrow screen, where the menu is closed. */
export function Header({
  open,
  menuRef,
  onMenu,
}: {
  open: boolean;
  menuRef: Ref<HTMLButtonElement>;
  onMenu: () => void;
}) {
  return (
    <header className="flex h-[52px] shrink-0 items-center gap-3 border-b border-line bg-paper px-4 min-[1100px]:hidden">
      <Button ref={menuRef} variant="ghost" size="sm" aria-expanded={open} onClick={onMenu}>
        <IconMenu size={16} />
        Menu
      </Button>
      <span className="text-sm font-bold text-dark">Namma MedMate admin</span>
    </header>
  );
}
