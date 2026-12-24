import { Button, Text } from "@medmate/ui";
import { partsColumns } from "@/components/molecules/partsColumns";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { RequestLink } from "@/components/molecules/RequestLink";
import { FactList, Section } from "@/components/molecules/Section";
import { paymentColumns } from "@/components/organisms";
import type { PayoutHold } from "@/libs/types/payouts";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { holdText } from "@/libs/utils/payouts/model";
import { useCan } from "@/store/slices/auth";
import type { ShopPart } from "../ShopPayoutsPage";

export function ShopOverview({
  shop,
  onRelease,
}: Pick<ShopPart, "shop"> & { onRelease: (hold: PayoutHold) => void }) {
  const payer = useCan()("payouts:act");
  const { due, live, holds } = shop;
  return (
    <>
      <Section title="Open money">
        <FactList
          columns={4}
          items={[
            due?.owes
              ? ["This pharmacy owes MedMate", money(due.owes)]
              : ["MedMate owes this pharmacy", money(shop.balance)],
            // Below zero nothing can be paid, and the parts must still add up to the first amount.
            [
              Number(due?.toPay) < 0
                ? "Must be covered first"
                : due && due.bank !== "ready"
                  ? "Waits for bank details"
                  : "Can be paid now",
              money(due?.toPay ?? "0.00"),
            ],
            ["In the waiting time", money(due?.waiting ?? "0.00")],
            ["On hold", money(due?.held ?? "0.00")],
          ]}
        />
        {due ? (
          <Text className="mt-3 text-[12.5px] text-muted">
            The first amount also holds what is in a payment that is not marked as paid.
          </Text>
        ) : null}
      </Section>
      {due ? (
        <Section title="Orders and corrections that are in no payment" flush>
          <PlainTable
            caption="Orders and corrections that are in no payment"
            columns={[
              {
                key: "orders",
                header: "Orders",
                cellClassName: "tabular-nums",
                render: (row) => row.orders,
              },
              ...partsColumns<typeof due>((row) => row.parts),
            ]}
            rows={[due]}
            rowKey={(row) => row.pharmacyId}
          />
        </Section>
      ) : null}
      <Section
        title="Payments that are not finished"
        flush={live.length > 0}
        action={
          <RecordLink
            to={`/payouts/payments?pharmacyId=${shop.pharmacyId}`}
            className="text-[13px]"
          >
            All payments
          </RecordLink>
        }
      >
        {live.length > 0 ? (
          <PlainTable
            caption="Payments that are not finished"
            columns={paymentColumns}
            rows={live}
            rowKey={(row) => row.id}
          />
        ) : (
          <Text className="text-[13.5px] text-muted">No payment is open.</Text>
        )}
      </Section>
      <Section title="Holds" flush={holds.length > 0}>
        {holds.length > 0 ? (
          <PlainTable
            caption="Holds"
            columns={[
              { key: "what", header: "On hold", render: holdText },
              {
                key: "set",
                header: "Set",
                render: (row) => `${formatWhen(row.setAt)}, ${row.setBy ?? "—"}`,
              },
              {
                key: "released",
                header: "Released",
                render: (row) =>
                  row.releasedAt ? (
                    <>
                      {formatWhen(row.releasedAt)}, {row.releasedBy ?? "—"}
                      <Text className="text-[12.5px] text-muted">{row.releaseReason}</Text>
                    </>
                  ) : row.request ? (
                    <>
                      Waits for an admin. <RequestLink id={row.request} />
                    </>
                  ) : row.source === "lock" && shop.locked ? (
                    "Unlock the pharmacy first"
                  ) : payer ? (
                    <Button
                      type="button"
                      size="sm"
                      variant="line"
                      aria-label={`Release hold: ${holdText(row)}`}
                      onClick={() => onRelease(row)}
                    >
                      Release hold
                    </Button>
                  ) : (
                    "No"
                  ),
              },
            ]}
            rows={holds}
            rowKey={(row) => row.id}
          />
        ) : (
          <Text className="text-[13.5px] text-muted">Nothing was put on hold.</Text>
        )}
      </Section>
    </>
  );
}
