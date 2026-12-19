import type { ReactNode } from "react";
import { Button, Stack } from "@medmate/ui";
import { BrandLogo } from "@/components/atoms/BrandLogo";

export function SetupShell({
  children,
  onSignOut,
}: {
  children: ReactNode;
  onSignOut: () => void;
}) {
  return (
    <Stack
      align="center"
      justify="center"
      className="fixed inset-0 z-[90] bg-[radial-gradient(60%_50%_at_50%_0%,rgba(143,212,168,0.18),transparent_60%),linear-gradient(135deg,#10301d,#0c2516)] p-6"
    >
      <Stack className="w-full max-w-[480px] gap-3 rounded-[20px] bg-paper p-6 shadow-pop">
        <BrandLogo className="h-12 rounded-md bg-[#0c2516] px-2 py-1" />
        {children}
        <Button type="button" variant="ghost" onClick={onSignOut}>
          Log out
        </Button>
      </Stack>
    </Stack>
  );
}
