import { createPortal } from "react-dom";
import type { ReactNode } from "react";
import { usePageActionsHost } from "./PageChromeContext";

export function PageActions({ children }: { children: ReactNode }) {
  const host = usePageActionsHost();
  if (host) return createPortal(children, host);
  return <>{children}</>;
}
