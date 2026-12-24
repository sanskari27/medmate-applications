import { Button, Input } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import type { DraftLine } from "../../sheetLines";

const sheetField =
  "h-8 w-full min-w-0 rounded-xs border-transparent bg-transparent px-2 text-[13px] shadow-none hover:border-line-2 hover:bg-paper focus:border-mid focus:bg-paper focus:shadow-focus";

const selectClass = cn(sheetField, "cursor-pointer pr-8 text-left");

/** The editable rows. The table scrolls inside its own frame. */
export function LinesTable({
  lines,
  fault,
  onChange,
  onRemove,
}: {
  lines: DraftLine[];
  /** The row number, from 1, that the last problem is about. 0 for none. */
  fault: number;
  onChange: (key: string, field: keyof DraftLine, value: string) => void;
  onRemove: (key: string) => void;
}) {
  return (
    <div
      role="region"
      aria-label="Lines"
      tabIndex={0}
      className="max-h-[min(36rem,70dvh)] overflow-auto"
    >
      <table className="w-full min-w-[1000px] table-fixed border-separate border-spacing-0 text-left">
        <caption className="sr-only">Inventory lines</caption>
        <colgroup>
          <col className="w-9" />
          <col />
          <col className="w-[8.5rem]" />
          <col className="w-[10.25rem]" />
          <col className="w-[4.75rem]" />
          <col className="w-[4.75rem]" />
          <col className="w-[5.5rem]" />
          <col className="w-[5.5rem]" />
          <col className="w-[5.25rem]" />
          <col className="w-14" />
        </colgroup>
        <thead className="sticky top-0 z-10">
          <tr>
            <th
              scope="col"
              className="sticky left-0 z-20 border-b border-line bg-wash-2 px-1 py-2 text-center text-[12.5px] font-semibold text-muted"
            >
              <span className="sr-only">Row</span>
              <span aria-hidden>#</span>
            </th>
            <th
              scope="col"
              className="sticky left-9 z-20 border-r border-b border-line bg-wash-2 px-3 py-2 text-[12.5px] font-semibold text-muted"
            >
              Product
            </th>
            {["Batch", "Expiry"].map((label) => (
              <th
                key={label}
                scope="col"
                className="border-b border-line bg-wash-2 px-2 py-2 text-[12.5px] font-semibold text-muted"
              >
                {label}
              </th>
            ))}
            {["Qty", "Free", "Rate", "MRP"].map((label) => (
              <th
                key={label}
                scope="col"
                className="border-b border-line bg-wash-2 px-2 py-2 text-right text-[12.5px] font-semibold text-muted"
              >
                {label}
              </th>
            ))}
            <th
              scope="col"
              className="border-b border-line bg-wash-2 px-2 py-2 text-[12.5px] font-semibold text-muted"
            >
              GST %
            </th>
            <th scope="col" className="border-b border-line bg-wash-2 px-2 py-2">
              <span className="sr-only">Delete</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {lines.map((line, index) => {
            const marked = index + 1 === fault;
            const sticky = cn(
              "sticky z-[1] border-b border-line",
              marked ? "bg-rose-bg" : "bg-paper group-hover:bg-wash-2",
            );
            return (
              <tr
                key={line.key}
                id={`prep-row-${index + 1}`}
                className={cn("group", marked ? "bg-rose-bg" : "hover:bg-wash-2")}
              >
                <td className={cn(sticky, "left-0 w-9 px-1 text-center")}>
                  <span className="text-[12.5px] tabular-nums text-muted">{index + 1}</span>
                </td>
                <th scope="row" className={cn(sticky, "left-9 border-r px-3 py-1.5 text-left")}>
                  <span className="block truncate text-[13px] font-bold" title={line.productName}>
                    {line.productName}
                  </span>
                  <span className="block truncate font-mono text-[12.5px] font-medium text-muted">
                    {line.productId}
                  </span>
                </th>
                <td className="border-b border-line p-1">
                  <Input
                    aria-label={`Batch for ${line.productName}`}
                    className={cn(sheetField, "w-full min-w-0")}
                    value={line.batchNo}
                    maxLength={40}
                    autoComplete="off"
                    autoCorrect="off"
                    autoCapitalize="none"
                    spellCheck={false}
                    enterKeyHint="next"
                    onChange={(event) => onChange(line.key, "batchNo", event.target.value)}
                  />
                </td>
                <td className="border-b border-line p-1">
                  <Input
                    aria-label={`Expiry for ${line.productName}`}
                    type="month"
                    className={cn(sheetField, "w-full min-w-0")}
                    value={line.expiry}
                    onChange={(event) => onChange(line.key, "expiry", event.target.value)}
                  />
                </td>
                {(
                  [
                    ["qty", "Qty", "numeric"],
                    ["free", "Free", "numeric"],
                    ["rate", "Rate", "decimal"],
                    ["mrp", "MRP", "decimal"],
                  ] as const
                ).map(([field, label, mode]) => (
                  <td key={field} className="border-b border-line p-1">
                    <Input
                      aria-label={`${label} for ${line.productName}`}
                      className={cn(sheetField, "w-full text-right tabular-nums")}
                      inputMode={mode}
                      enterKeyHint="next"
                      value={line[field]}
                      onChange={(event) => onChange(line.key, field, event.target.value)}
                    />
                  </td>
                ))}
                <td className="border-b border-line p-1">
                  <select
                    aria-label={`GST for ${line.productName}`}
                    data-slot="select"
                    className={selectClass}
                    value={line.gst}
                    onChange={(event) => onChange(line.key, "gst", event.target.value)}
                  >
                    <option value="">—</option>
                    <option value="0">0</option>
                    <option value="5">5</option>
                    <option value="12">12</option>
                    <option value="18">18</option>
                  </select>
                </td>
                <td className="border-b border-line px-2">
                  <Button
                    type="button"
                    variant="line"
                    size="sm"
                    aria-label={`Delete ${line.productName}`}
                    className="size-8 border-transparent px-0 text-muted hover:border-[#dc26262e] hover:bg-rose-bg hover:text-rose-ink"
                    onClick={() => onRemove(line.key)}
                  >
                    <IconTrash />
                  </Button>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

function IconTrash() {
  return (
    <svg
      width="15"
      height="15"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden
    >
      <path d="M4 7h16" />
      <path d="M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2" />
      <path d="M6 7l1 12a1 1 0 0 0 1 .9h8a1 1 0 0 0 1-.9L18 7" />
      <path d="M10 11v5M14 11v5" />
    </svg>
  );
}
