import { Text } from "@medmate/ui";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section } from "@/components/molecules/Section";
import type { AdminOrderDetail } from "@/libs/types/orders";
import { formatWhen, statusLabel } from "@/libs/utils/orders/model";

/** The side area: who is part of this order, and what happened. */
export function OrderPeople({ detail: { order, rider } }: { detail: AdminOrderDetail }) {
  return (
    <>
      <Section title="Customer">
        <FactList
          items={[
            ["Name", order.customer?.displayName],
            ["Phone", order.customer?.phone],
            ["Wallet balance", order.reward ? String(order.reward.walletBalance) : null],
            ["Account", order.customer?.accountId],
          ]}
        />
      </Section>
      <Section title="Rider">
        {rider ? (
          <FactList
            items={[
              [
                "Name",
                <RecordLink to={`/riders/${rider.accountId}`} right="rider-bank:read">
                  {rider.displayName ?? "Open rider"}
                </RecordLink>,
              ],
              ["Phone", rider.phone],
              ["Account", rider.accountId],
            ]}
          />
        ) : (
          <Text className="text-[13.5px] text-muted">No rider assigned yet.</Text>
        )}
      </Section>
      <Section title="Timeline">
        {order.events.length === 0 ? (
          <Text className="text-[13.5px] text-muted">No status events yet.</Text>
        ) : (
          <ol className="m-0 grid list-none gap-3 p-0">
            {order.events.map((event, index) => (
              <li
                key={`${event.occurredAt}-${index}`}
                className="flex flex-wrap items-center justify-between gap-x-3 gap-y-1"
              >
                <Text className="text-[13.5px] font-medium text-ink">
                  {statusLabel(event.status)}
                </Text>
                <time dateTime={event.occurredAt} className="text-[12.5px] text-muted">
                  {formatWhen(event.occurredAt)}
                </time>
              </li>
            ))}
          </ol>
        )}
      </Section>
    </>
  );
}
