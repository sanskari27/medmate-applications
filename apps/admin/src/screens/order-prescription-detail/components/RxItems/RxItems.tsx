import { PlainTable } from "@/components/molecules/PlainTable";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import type { StaffOrder } from "@/libs/types/orderPrescriptions";
import { money } from "@/libs/utils/orderPrescriptions/model";

export function RxItems({ order }: { order: StaffOrder }) {
  const totals: Fact[] = [
    ["Merchandise", money(order.merchandise)],
    ["Delivery", money(order.deliveryFee ?? order.delivery)],
    ...(Number(order.discount) > 0 ? [["Discount", `−${money(order.discount)}`] as Fact] : []),
    ["Payable", money(order.payable)],
  ];
  return (
    <Section title="Items" flush>
      <PlainTable
        caption="Items"
        columns={[
          {
            key: "name",
            header: "Product",
            render: (line) => (
              <div className="grid justify-items-start gap-1">
                {line.name}
                {line.requiresPrescription ? <StatusPill tone="warn" label="Rx required" /> : null}
              </div>
            ),
          },
          {
            key: "qty",
            header: "Qty",
            align: "right",
            cellClassName: "tabular-nums",
            render: (line) => line.qty,
          },
          {
            key: "unit",
            header: "Unit",
            align: "right",
            cellClassName: "whitespace-nowrap tabular-nums",
            render: (line) => money(line.unitPrice),
          },
          {
            key: "total",
            header: "Total",
            align: "right",
            cellClassName: "whitespace-nowrap tabular-nums",
            render: (line) => money(line.lineTotal),
          },
        ]}
        rows={order.lines}
        rowKey={(line) => `${line.productId}-${line.pharmacyId}`}
      />
      <div className="border-t border-line p-4">
        <FactList columns={4} items={totals} />
      </div>
    </Section>
  );
}
