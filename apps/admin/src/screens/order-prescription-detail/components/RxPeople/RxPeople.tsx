import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section } from "@/components/molecules/Section";
import type { StaffOrder } from "@/libs/types/orderPrescriptions";
import { shortId } from "@/libs/utils/orderPrescriptions/model";

export function RxPeople({ order }: { order: StaffOrder }) {
  const { customer, address } = order;
  return (
    <>
      <Section title="Customer">
        <FactList
          items={[
            ["Name", customer?.displayName ?? address?.receiverName],
            ["Phone", customer?.phone ?? address?.receiverPhone],
            [
              "Order",
              <RecordLink to={`/orders/${order.id}`} right="orders:read">
                Order {shortId(order.id)}
              </RecordLink>,
            ],
          ]}
        />
      </Section>
      {address ? (
        <Section title="Delivery">
          <FactList
            items={[
              ["Receiver", address.receiverName],
              ["Receiver phone", address.receiverPhone],
              ["Address", [address.line1, address.line2].filter(Boolean).join(", ")],
              [
                "Area",
                [address.landmark, address.city, address.pincode].filter(Boolean).join(" · "),
              ],
              ["Label", address.label],
              ["Instructions", order.deliveryInstructions],
            ]}
          />
        </Section>
      ) : null}
    </>
  );
}
