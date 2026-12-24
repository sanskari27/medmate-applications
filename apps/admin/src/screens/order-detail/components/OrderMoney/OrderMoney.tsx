import { type DataTableColumn, Text } from "@medmate/ui";
import { Notice } from "@/components/molecules/Notice";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section } from "@/components/molecules/Section";
import type { LinkedBill, OrderDetail } from "@/libs/types/orders";
import { formatWhen, money, paymentLabel, statusLabel } from "@/libs/utils/orders/model";

function feeRows(order: OrderDetail) {
  return [
    ["Merchandise", order.merchandise],
    ["Delivery", order.deliveryFee ?? order.delivery],
    ["Discount", order.discount],
    ["Tax", order.taxTotal],
    ["Platform fee", order.platformFee],
    ["Handling fee", order.handlingFee],
    ["COD fee", order.codFee],
    ["Instant fee", order.instantFee],
  ] as const;
}

function billColumns(order: OrderDetail): DataTableColumn<LinkedBill>[] {
  return [
    {
      key: "number",
      header: "Number",
      cellClassName: "font-semibold text-ink",
      render: (bill) => bill.number,
    },
    {
      key: "pharmacy",
      header: "Pharmacy",
      render: (bill) => (
        <RecordLink to={`/pharmacies/${bill.pharmacyId}`} right="pharmacies:read">
          {order.pharmacies.find((row) => row.pharmacyId === bill.pharmacyId)?.name ??
            bill.pharmacyId}
        </RecordLink>
      ),
    },
    {
      key: "sold",
      header: "Sold",
      cellClassName: "whitespace-nowrap",
      render: (bill) => <time dateTime={bill.soldAt}>{formatWhen(bill.soldAt)}</time>,
    },
    {
      key: "payable",
      header: "Payable",
      align: "right",
      cellClassName: "font-semibold whitespace-nowrap tabular-nums text-ink",
      render: (bill) => money(bill.payable),
    },
  ];
}

export function OrderMoney({ order, bills }: { order: OrderDetail; bills: LinkedBill[] }) {
  return (
    <>
      <Section title="Amounts">
        {order.currency !== "INR" ? (
          <div className="mb-3">
            <Notice tone="warn">This order is in {order.currency}, not in rupees.</Notice>
          </div>
        ) : null}
        <dl className="m-0 max-w-[420px] text-[13.5px]">
          {feeRows(order).map(([label, value]) => (
            <div key={label} className="flex items-baseline justify-between gap-3 py-1">
              <dt className="text-muted">{label}</dt>
              <dd className="m-0 tabular-nums text-ink">{money(value)}</dd>
            </div>
          ))}
          <div className="mt-1.5 flex items-baseline justify-between gap-3 border-t border-line-2 pt-2.5 font-bold text-ink">
            <dt>Payable</dt>
            <dd className="m-0 text-base tabular-nums">{money(order.payable)}</dd>
          </div>
        </dl>
      </Section>
      <Section title="Payment">
        {order.payment ? (
          <FactList
            columns={2}
            items={[
              ["Provider", order.payment.provider],
              ["Status", statusLabel(order.payment.status)],
              ["Environment", order.payment.environment],
              ["Cashfree order", order.payment.orderId],
            ]}
          />
        ) : (
          <Text className="text-[13.5px] text-muted">
            No online payment session on this order ({paymentLabel(order.paymentMethod)}).
          </Text>
        )}
      </Section>
      <Section title="Bills" flush={bills.length > 0}>
        {bills.length === 0 ? (
          <Text className="text-[13.5px] text-muted">No online bills linked yet.</Text>
        ) : (
          <PlainTable
            caption="Bills of this order"
            columns={billColumns(order)}
            rows={bills}
            rowKey={(bill) => `${bill.pharmacyId}-${bill.number}`}
          />
        )}
      </Section>
    </>
  );
}
