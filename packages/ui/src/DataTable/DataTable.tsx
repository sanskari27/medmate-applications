import type { KeyboardEvent, MouseEvent, ReactNode } from "react";
import { Box } from "../Box";
import { cn } from "../cn";

const CONTROL = "a, button, input, select, textarea, label, [data-row-action]";

const headCell =
  "sticky top-0 z-[1] border-b border-line bg-wash px-3.5 py-[11px] text-xs font-bold tracking-[0.07em] whitespace-nowrap text-mid uppercase";
const bodyCell = "border-t border-line px-3.5 py-[12px] align-middle text-13 text-ink-2";

export type DataTableColumn<T> = {
  key: string;
  header: ReactNode;
  align?: "left" | "right";
  headerClassName?: string;
  cellClassName?: string | ((row: T) => string);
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
          <thead>
            <tr>
              {columns.map((column) => (
                <th
                  key={column.key}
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
                    )}
                    tabIndex={interactive ? 0 : undefined}
                    onClick={interactive ? (event) => activate(row, event) : undefined}
                    onKeyDown={
                      interactive
                        ? (event) => {
                            if (event.key !== "Enter" && event.key !== " ") return;
                            event.preventDefault();
                            activate(row, event);
                          }
                        : undefined
                    }
                  >
                    {columns.map((column) => (
                      <td
                        key={column.key}
                        className={cn(
                          bodyCell,
                          column.align === "right" && "text-right",
                          typeof column.cellClassName === "function"
                            ? column.cellClassName(row)
                            : column.cellClassName,
                        )}
                      >
                        {column.render(row)}
                      </td>
                    ))}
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
