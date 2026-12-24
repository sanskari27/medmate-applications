import { DataTable, type DataTableColumn } from "@medmate/ui";

// 04: the first column stays in view when the table is wider than the screen.
const FIRST = "sticky left-0";

// A scrollbar that is always drawn says that more columns follow. macOS hides its own.
const SCROLLBAR =
  "[&>div::-webkit-scrollbar]:h-2.5 [&>div::-webkit-scrollbar-thumb]:rounded-full [&>div::-webkit-scrollbar-thumb]:border-2 [&>div::-webkit-scrollbar-thumb]:border-solid [&>div::-webkit-scrollbar-thumb]:border-paper [&>div::-webkit-scrollbar-thumb]:bg-[#768e81]";

/**
 * The one table style of the portal: for a list, and inside a `Section` with `flush`.
 * The first column names the row.
 */
export function PlainTable<Row>({
  caption,
  columns,
  rows,
  rowKey,
  rowInteractive,
  onRowActivate,
}: {
  /** Names the table for a screen reader. */
  caption: string;
  columns: DataTableColumn<Row>[];
  rows: Row[];
  rowKey: (row: Row) => string;
  rowInteractive?: (row: Row) => boolean;
  /** A click on the row. The first column must hold a link that does the same. */
  onRowActivate?: (row: Row) => void;
}) {
  return (
    <DataTable
      caption={caption}
      className={`rounded-none border-x-0 border-b-0 shadow-none first:border-t-0 ${SCROLLBAR}`}
      rowClassName="bg-paper even:bg-paper hover:bg-wash-2"
      columns={columns.map((column, index) => ({
        ...column,
        rowHeader: index === 0,
        headerClassName: `border-line-2 bg-wash-2 px-4 py-2 text-xs font-semibold tracking-normal text-muted normal-case ${index === 0 ? `${FIRST} z-[2]` : ""} ${column.headerClassName ?? ""}`,
        cellClassName: (row: Row) =>
          `px-4 py-2.5 align-top text-[13.5px] ${index === 0 ? `${FIRST} z-[1] bg-inherit` : ""} ${
            typeof column.cellClassName === "function"
              ? column.cellClassName(row)
              : (column.cellClassName ?? "")
          }`,
      }))}
      rows={rows}
      rowKey={rowKey}
      rowTabStop={false}
      rowInteractive={rowInteractive}
      onRowActivate={onRowActivate}
    />
  );
}
