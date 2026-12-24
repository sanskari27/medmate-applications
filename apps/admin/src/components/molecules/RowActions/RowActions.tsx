import type { ReactNode } from "react";

/** The buttons of one table row. 04 rule 7: `danger` stands apart from the usual next step. */
export function RowActions({ children, danger }: { children?: ReactNode; danger?: ReactNode }) {
  return (
    <span className="inline-flex items-center gap-1.5">
      {children}
      {danger ? <span className="ml-3 border-l border-line-2 pl-4">{danger}</span> : null}
    </span>
  );
}
