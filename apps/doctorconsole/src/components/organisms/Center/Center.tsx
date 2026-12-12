import type { ReactNode } from "react";
import { Stack } from "@medmate/ui";

export function Center({ children }: { children: ReactNode }) {
  return (
    <Stack className="grid min-h-dvh w-full place-items-center overflow-auto bg-canvas p-8 max-[767px]:px-4 max-[767px]:py-5">
      <Stack className="w-full max-w-[440px]">{children}</Stack>
    </Stack>
  );
}
