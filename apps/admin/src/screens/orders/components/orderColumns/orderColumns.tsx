import { type DataTableColumn, Text } from "@medmate/ui";
import { Age } from "@/components/molecules/Age";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import type { OrderSummary } from "@/libs/types/orders";
import {
  deliveryLabel,
  formatWhen,
  money,
  paymentLabel,
  shortId,
  statusLabel,
  statusTone,
} from "@/libs/utils/orders/model";

function second(line: string) {
  return <Text className="mt-0.5 text-[12.5px] whitespace-nowrap text-muted">{line}</Text>;
}

function parts(...values: (string | false | null)[]) {
  return values.filter(Boolean).join(" · ") || "—";
}

/** `waiting` adds how long the order is open, for the list of stuck orders. */
export function orderColumns(waiting: boolean): DataTableColumn<OrderSummary>[] {
  const age: DataTableColumn<OrderSummary> = {
    key: "age",
    header: "Open for",
    render: (row) => <Age since={row.createdAt} />,
  };
  return [
    {
      key: "order",
      header: "Order",
      cellClassName: "whitespace-nowrap",
      render: (row) => (
        <>
          <RecordLink to={`/orders/${row.id}`} title={row.id} className="font-mono">
            {shortId(row.id)}
          </RecordLink>
          <time dateTime={row.createdAt} className="mt-0.5 block text-[12.5px] text-muted">
            {formatWhen(row.createdAt)}
          </time>
        </>
      ),
    },
    ...(waiting ? [age] : []),
    {
      key: "status",
      header: "Status",
      render: (row) => <StatusPill tone={statusTone(row.status)} label={statusLabel(row.status)} />,
    },
    {
      key: "customer",
      header: "Customer",
      render: (row) => {
        const name = row.customerName?.trim();
        return (
          <>
            <Text className="font-medium text-ink">
              {name || row.customerPhone || "Unknown customer"}
            </Text>
            {second(
              parts(
                name ? row.customerPhone : null,
                [row.city, row.pincode].filter(Boolean).join(" "),
              ),
            )}
          </>
        );
      },
    },
    {
      key: "pharmacy",
      header: "Pharmacy",
      render: (row) => (
        <>
          <Text className="min-w-[160px] font-medium text-ink">
            {row.pharmacyNames.join(", ") || "—"}
          </Text>
          {second(
            parts(
              deliveryLabel(row.deliveryType),
              `${row.lineCount} ${row.lineCount === 1 ? "item" : "items"}`,
              row.requiresPrescription && "Rx",
              row.riderAssigned && "Rider",
            ),
          )}
        </>
      ),
    },
    {
      key: "payment",
      header: "Payment",
      render: (row) => (
        <>
          <Text className="font-medium whitespace-nowrap text-ink">
            {paymentLabel(row.paymentMethod)}
          </Text>
          {second(parts(statusLabel(row.paymentStatus), row.couponCode))}
        </>
      ),
    },
    {
      key: "payable",
      header: "Payable",
      align: "right",
      cellClassName: "font-semibold whitespace-nowrap tabular-nums text-ink",
      render: (row) => money(row.payable),
    },
  ];
}
