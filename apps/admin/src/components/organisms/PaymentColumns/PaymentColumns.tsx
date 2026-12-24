import { type DataTableColumn, Text } from "@medmate/ui";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import type { PaymentRow } from "@/libs/types/payouts";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { paymentView, shopName } from "@/libs/utils/payouts/model";

/** The columns of every list of payments to pharmacies. */
export const paymentColumns: DataTableColumn<PaymentRow>[] = [
  {
    key: "pharmacy",
    header: "Payment to",
    cellClassName: "min-w-[200px]",
    render: (row) => (
      <RecordLink to={`/payouts/payments/${row.id}`}>{shopName(row.pharmacy)}</RecordLink>
    ),
  },
  {
    key: "total",
    header: "Amount",
    align: "right",
    cellClassName: "whitespace-nowrap font-semibold tabular-nums text-ink",
    render: (row) => money(row.total),
  },
  {
    key: "state",
    header: "State",
    render: (row) => (
      <>
        <StatusPill {...paymentView(row)} />
        {row.newBank ? (
          <Text className="mt-0.5 max-w-[26ch] text-[12.5px] text-rose-ink">
            Made for {row.newBank.madeFor}, but the bank details changed since. Open it before you
            transfer anything.
          </Text>
        ) : null}
      </>
    ),
  },
  {
    key: "prepared",
    header: "Prepared by",
    render: (row) => (
      <>
        {row.preparedBy ?? "—"}
        <time
          dateTime={row.preparedAt}
          className="block text-[12.5px] whitespace-nowrap text-muted"
        >
          {formatWhen(row.preparedAt)}
        </time>
      </>
    ),
  },
  { key: "approved", header: "Approved by", render: (row) => row.approvedBy ?? "—" },
  {
    key: "reference",
    header: "Reference",
    cellClassName: "break-all",
    render: (row) => row.reference ?? "—",
  },
  {
    key: "paidOn",
    header: "Day at the bank",
    cellClassName: "whitespace-nowrap",
    render: (row) => (row.paidOn ? formatWhen(row.paidOn) : "—"),
  },
];
