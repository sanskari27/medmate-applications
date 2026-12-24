import type { DataTableColumn } from "@medmate/ui";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import type { Cashout } from "@/libs/types/riderCash";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { cashoutView, referenceText } from "@/libs/utils/riderCash/model";

/** The columns of a list of cash-outs of one rider. */
export const cashoutColumns: DataTableColumn<Cashout>[] = [
  {
    key: "asked",
    header: "Asked for",
    cellClassName: "whitespace-nowrap",
    render: (row) => (
      <RecordLink to={`/cash-outs/${row.id}`}>{formatWhen(row.createdAt)}</RecordLink>
    ),
  },
  { key: "state", header: "State", render: (row) => <StatusPill {...cashoutView(row)} /> },
  { key: "reference", header: "Reference", render: (row) => referenceText(row) ?? "—" },
  {
    key: "amount",
    header: "Amount",
    align: "right",
    cellClassName: "whitespace-nowrap tabular-nums text-ink",
    render: (row) => money(row.amount),
  },
];
