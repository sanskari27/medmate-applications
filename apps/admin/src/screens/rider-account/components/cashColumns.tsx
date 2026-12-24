import type { DataTableColumn } from "@medmate/ui";
import { RecordLink } from "@/components/molecules/RecordLink";
import { RequestLink } from "@/components/molecules/RequestLink";
import type { CashLine } from "@/libs/types/riderCash";
import { formatWhen, money, shortId } from "@/libs/utils/orders/model";
import { cashWhat, signed } from "@/libs/utils/riderCash/model";

const number = "whitespace-nowrap tabular-nums";

/** Every entry about the cash of one rider, with both sums after it. */
const cashColumns: DataTableColumn<CashLine>[] = [
  {
    key: "at",
    header: "Date",
    cellClassName: "whitespace-nowrap",
    render: (row) => <time dateTime={row.at}>{formatWhen(row.at)}</time>,
  },
  {
    key: "what",
    header: "What",
    cellClassName: "min-w-[230px]",
    render: (row) => (
      <>
        <span className="text-ink">{cashWhat(row)}</span>{" "}
        {row.orderId ? (
          <RecordLink to={`/orders/${row.orderId}`} right="orders:read" className="font-mono">
            {shortId(row.orderId)}
          </RecordLink>
        ) : null}
        <span className="block text-[12.5px] text-muted">
          Receipt {row.receipt}
          {row.correctsId ? ` corrects ${row.correctsId.slice(0, 8).toUpperCase()}` : ""}
          {row.reference ? `, reference ${row.reference}` : ""}
          {row.orderId || !row.by ? "" : `, by ${row.by}`}
        </span>
        {row.reason || row.note ? (
          <span className="block text-[12.5px] text-muted">
            {[row.reason, row.note].filter(Boolean).join(". ")}
          </span>
        ) : null}
        {row.approvalId ? <RequestLink id={row.approvalId} own={row.mine} /> : null}
      </>
    ),
  },
  {
    key: "amount",
    header: "Cash",
    align: "right",
    cellClassName: number,
    render: (row) => signed(row.amount),
  },
  {
    key: "owed",
    header: "Debt",
    align: "right",
    cellClassName: number,
    render: (row) => signed(row.owed),
  },
  {
    key: "heldAfter",
    header: "Holds after",
    align: "right",
    cellClassName: `${number} font-semibold text-ink`,
    render: (row) => money(row.heldAfter),
  },
  {
    key: "owedAfter",
    header: "Owes after",
    align: "right",
    cellClassName: `${number} font-semibold text-ink`,
    render: (row) => money(row.owedAfter),
  },
];

/** Most riders never owe anything. Without the two empty columns the buttons fit on a tablet. */
export function cashColumnsFor(rows: CashLine[]): DataTableColumn<CashLine>[] {
  const debt = rows.some((row) => Number(row.owed) !== 0 || Number(row.owedAfter) !== 0);
  return debt ? cashColumns : cashColumns.filter(({ key }) => !key.startsWith("owed"));
}
