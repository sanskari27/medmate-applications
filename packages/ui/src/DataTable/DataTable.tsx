import type { KeyboardEvent, MouseEvent, ReactNode } from "react";
import { Box } from "../Box";
import { cn } from "../cn";

const CONTROL = "a, button, input, select, textarea, label, [data-row-action]";

const headCell =
  "sticky top-0 z-[1] border-b border-line bg-wash px-3.5 py-[11px] text-xs font-bold tracking-[0.07em] whitespace-nowrap text-ink-2 uppercase";
const bodyCell = "border-t border-line px-3.5 py-[12px] align-middle text-13 text-ink-2";

export type DataTableColumn<T> = {
  key: string;
  header: ReactNode;
  align?: "left" | "right";
  headerClassName?: string;
  cellClassName?: string | ((row: T) => string);
  /** This cell names its row for a screen reader. */
  rowHeader?: boolean;
  render: (row: T) => ReactNode;
};

export type DataTableProps<T> = {
  columns: DataTableColumn<T>[];
  rows: T[];
  rowKey: (row: T) => string;
  empty?: ReactNode;
  onRowActivate?: (row: T) => void;
  rowInteractive?: (row: T) => boolean;
  footer?: ReactNode;
  className?: string;
  tableClassName?: string;
  rowClassName?: string;
  /** Names the table for a screen reader. It is not visible. */
  caption?: string;
  /** False when a link in the row already opens it, so the keyboard stops there once. */
  rowTabStop?: boolean;
};

function isControlTarget(target: EventTarget | null) {
  return target instanceof Element && Boolean(target.closest(CONTROL));
}

export function DataTable<T>({
  columns,
  rows,
  rowKey,
  empty,
  onRowActivate,
  rowInteractive,
  footer,
  className,
  tableClassName,
  rowClassName,
  caption,
  rowTabStop = true,
}: DataTableProps<T>) {
  function activate(row: T, event: MouseEvent | KeyboardEvent) {
    if (isControlTarget(event.target)) return;
    onRowActivate?.(row);
  }

  return (
    <Box
      data-slot="data-table"
      className={cn("overflow-hidden rounded-md border border-line bg-paper shadow-sm", className)}
    >
      <Box className="overflow-x-auto">
        <table className={cn("w-full border-separate border-spacing-0 text-13", tableClassName)}>
          {caption ? <caption className="sr-only">{caption}</caption> : null}
          <thead>
            <tr>
              {columns.map((column) => (
                <th
                  key={column.key}
                  scope="col"
                  className={cn(
                    headCell,
                    column.align === "right" ? "text-right" : "text-left",
                    column.headerClassName,
                  )}
                >
                  {column.header}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.length === 0 ? (
              <tr>
                <td
                  colSpan={Math.max(columns.length, 1)}
                  className={cn(bodyCell, "text-center text-muted")}
                >
                  {empty}
                </td>
              </tr>
            ) : (
              rows.map((row) => {
                const interactive =
                  Boolean(onRowActivate) && (!rowInteractive || rowInteractive(row));
                return (
                  <tr
                    key={rowKey(row)}
                    className={cn(
                      "transition-colors duration-100 even:bg-wash-2/70 hover:bg-wash",
                      interactive && "cursor-pointer",
                      rowClassName,
                    )}
                    tabIndex={interactive && rowTabStop ? 0 : undefined}
                    onClick={interactive ? (event) => activate(row, event) : undefined}
                    onKeyDown={
                      interactive
                        ? (event) => {
                            if (event.key !== "Enter" && event.key !== " ") return;
                            // A link or a button in the row keeps its own key.
                            if (isControlTarget(event.target)) return;
                            event.preventDefault();
                            activate(row, event);
                          }
                        : undefined
                    }
                  >
                    {columns.map((column) => {
                      const Cell = column.rowHeader ? "th" : "td";
                      return (
                        <Cell
                          key={column.key}
                          scope={column.rowHeader ? "row" : undefined}
                          className={cn(
                            bodyCell,
                            column.rowHeader && "text-left font-normal",
                            column.align === "right" && "text-right",
                            typeof column.cellClassName === "function"
                              ? column.cellClassName(row)
                              : column.cellClassName,
                          )}
                        >
                          {column.render(row)}
                        </Cell>
                      );
                    })}
                  </tr>
                );
              })
            )}
          </tbody>
          {footer ? <tfoot>{footer}</tfoot> : null}
        </table>
      </Box>
    </Box>
  );
}
