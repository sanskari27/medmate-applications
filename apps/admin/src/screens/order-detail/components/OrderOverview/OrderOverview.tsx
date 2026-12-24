import { type DataTableColumn, Text } from "@medmate/ui";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import type { OrderAddress, OrderDetail, OrderLine, OrderPharmacy } from "@/libs/types/orders";
import { deliveryLabel, money, paymentLabel, statusLabel } from "@/libs/utils/orders/model";

function PharmacyLink({ id, name }: { id: string; name: string }) {
  return (
    <RecordLink to={`/pharmacies/${id}`} right="pharmacies:read">
      {name}
    </RecordLink>
  );
}

function lineColumns(pharmacies: OrderPharmacy[]): DataTableColumn<OrderLine>[] {
  return [
    {
      key: "product",
      header: "Product",
      render: (line) => (
        <div className="flex min-w-[220px] items-start gap-3">
          {line.image ? (
            <img
              src={line.image}
              alt=""
              className="size-10 shrink-0 rounded-xs border border-line object-cover"
            />
          ) : null}
          <div className="min-w-0">
            <Text className="font-semibold text-ink">{line.name}</Text>
            <Text className="mt-0.5 text-[12.5px] text-muted">
              {money(line.unitPrice)} each{line.requiresPrescription ? " · Rx required" : ""}
            </Text>
            <Text className="mt-0.5 font-mono text-xs break-all text-muted">{line.productId}</Text>
          </div>
        </div>
      ),
    },
    {
      key: "pharmacy",
      header: "Pharmacy",
      render: (line) => (
        <PharmacyLink
          id={line.pharmacyId}
          name={
            pharmacies.find((item) => item.pharmacyId === line.pharmacyId)?.name ?? line.pharmacyId
          }
        />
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
      key: "total",
      header: "Total",
      align: "right",
      cellClassName: "font-semibold whitespace-nowrap tabular-nums text-ink",
      render: (line) => money(line.lineTotal),
    },
  ];
}

const pharmacyColumns: DataTableColumn<OrderPharmacy>[] = [
  {
    key: "name",
    header: "Pharmacy",
    render: (row) => (
      <>
        <PharmacyLink id={row.pharmacyId} name={row.name ?? "Pharmacy"} />
        <Text className="mt-0.5 text-[12.5px] text-muted">
          {row.drugLicenceNo ?? "No licence on file"}
        </Text>
      </>
    ),
  },
  {
    key: "pharmacist",
    header: "Pharmacist",
    render: (row) => row.pharmacistName ?? "Pharmacist unknown",
  },
  {
    key: "distance",
    header: "Distance",
    align: "right",
    cellClassName: "whitespace-nowrap tabular-nums",
    render: (row) => (row.distanceKm == null ? "—" : `${row.distanceKm.toFixed(1)} km`),
  },
  ...(["merchandise", "delivery", "discount", "payable"] as const).map(
    (key): DataTableColumn<OrderPharmacy> => ({
      key,
      header: key === "merchandise" ? "Goods" : statusLabel(key),
      align: "right",
      cellClassName: `whitespace-nowrap tabular-nums ${key === "payable" ? "font-semibold text-ink" : ""}`,
      render: (row) => money(row[key]),
    }),
  ),
];

function etaText(eta: NonNullable<OrderDetail["eta"]>) {
  const minutes =
    eta.minutesLow != null && eta.minutesHigh != null
      ? `${eta.minutesLow}–${eta.minutesHigh} min`
      : null;
  const distance = eta.distanceKm == null ? null : `${eta.distanceKm.toFixed(1)} km`;
  return [minutes, distance].filter(Boolean).join(" · ");
}

function addressFacts(order: OrderDetail, address: OrderAddress): Fact[] {
  return [
    ["Receiver", address.receiverName],
    ["Phone", address.receiverPhone],
    [
      address.label ? `Address (${address.label})` : "Address",
      [address.line1, address.line2, address.landmark, address.city, address.pincode]
        .filter(Boolean)
        .join(", "),
    ],
    ["Instructions", order.deliveryInstructions],
    ["Time and distance", order.eta ? etaText(order.eta) : null],
  ];
}

export function OrderOverview({ order, showCode }: { order: OrderDetail; showCode: boolean }) {
  const paid = order.payment ? ` · ${statusLabel(order.payment.status)}` : "";
  return (
    <>
      <Section title="Summary">
        <FactList
          columns={4}
          items={[
            ["Order id", order.id],
            ["Payable", money(order.payable)],
            ["Payment", paymentLabel(order.paymentMethod) + paid],
            ["Delivery", deliveryLabel(order.deliveryType)],
            ["Coupon", order.couponCode],
            ...(showCode
              ? [
                  [
                    "Delivery code",
                    <span className="font-mono tracking-[0.18em]">{order.deliveryOtp}</span>,
                  ] satisfies Fact,
                ]
              : []),
          ]}
        />
      </Section>
      <Section title={`Items (${order.lines.length})`} flush>
        <PlainTable
          caption="Items of this order"
          columns={lineColumns(order.pharmacies)}
          rows={order.lines}
          rowKey={(line) => `${line.productId}-${line.pharmacyId}`}
        />
      </Section>
      <Section title="Delivery">
        {order.address ? (
          <FactList columns={2} items={addressFacts(order, order.address)} />
        ) : (
          <Text className="text-[13.5px] text-muted">No delivery address on this order.</Text>
        )}
      </Section>
      <Section title="Pharmacies" flush={order.pharmacies.length > 0}>
        {order.pharmacies.length === 0 ? (
          <Text className="text-[13.5px] text-muted">No pharmacy split on this order.</Text>
        ) : (
          <PlainTable
            caption="Pharmacies of this order"
            columns={pharmacyColumns}
            rows={order.pharmacies}
            rowKey={(row) => row.pharmacyId}
          />
        )}
      </Section>
    </>
  );
}
