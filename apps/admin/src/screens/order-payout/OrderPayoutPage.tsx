import { useParams } from "react-router-dom";
import { Button } from "@medmate/ui";
import { Notice } from "@/components/molecules/Notice";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import { RecordLink } from "@/components/molecules/RecordLink";
import { RequestLink } from "@/components/molecules/RequestLink";
import { FactList, Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { EntryTable, LoadedRecord, RecordPage } from "@/components/organisms";
import { useAsked } from "@/libs/hooks/useAsked";
import { STRICTER, useHoldable } from "@/libs/hooks/useHoldable";
import { useLoad } from "@/libs/hooks/useLoad";
import { useRecordAction } from "@/libs/hooks/useRecordAction";
import type { Entry, OrderPayout } from "@/libs/types/payouts";
import { sentNotice } from "@/libs/utils/approvals/model";
import { formatWhen, money, shortId } from "@/libs/utils/orders/model";
import { orderView, shopName } from "@/libs/utils/payouts/model";
import { payoutsService } from "@/services/payouts";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { fetchOrderPayout, selectOrderPayout } from "@/store/slices/payouts";
import { CorrectionDialog } from "./CorrectionDialog";

function back(pharmacyId: string) {
  return { to: `/payouts/shops/${pharmacyId}`, label: "Payouts of this pharmacy" };
}

export function OrderPayoutPage() {
  const { pharmacyId = "", payoutId = "" } = useParams();
  const key = `${pharmacyId}/${payoutId}`;
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectOrderPayout);
  const reload = useLoad(() => dispatch(fetchOrderPayout(key)), key);
  return (
    <LoadedRecord
      title="Payout of an order"
      back={back(pharmacyId)}
      state={detail}
      arg={key}
      loading="Loading order"
      failed="Could not open this order"
      onRetry={reload}
    >
      {(data) => <OrderRecord key={data.order.id} detail={data} />}
    </LoadedRecord>
  );
}

type Asked = "hold" | "correct" | Entry;

function OrderRecord({ detail }: { detail: OrderPayout }) {
  const { order, entries, sum, request, hold } = detail;
  const { pharmacyId, id } = order;
  const payer = useCan()("payouts:act");
  const action = useRecordAction(fetchOrderPayout, selectOrderPayout, `${pharmacyId}/${id}`);
  const { busy, error, notice, change } = action;
  const { asked, ask, close, problem } = useAsked<Asked>(action, () => [
    order.state,
    sum.amount,
    request,
    order.paymentStatus,
    hold?.id,
  ]);
  const holdable = useHoldable()(hold);

  return (
    <RecordPage
      title={`Payout of order ${shortId(order.orderId)}`}
      back={back(pharmacyId)}
      status={<StatusPill {...orderView(order.state)} />}
      sub={`${shopName(order.pharmacy)}, delivered on ${formatWhen(order.deliveredAt)}`}
      notice={notice}
      error={problem}
      warnings={
        request ? (
          <Notice tone="info">
            A correction waits for an admin. <RequestLink id={request} />
          </Notice>
        ) : null
      }
      actions={
        payer && !request ? (
          <Button type="button" variant="line" onClick={() => ask("correct")}>
            Add correction
          </Button>
        ) : null
      }
      danger={
        // After "sent" only a correction helps.
        holdable && order.paymentStatus !== "sent" && order.paymentStatus !== "paid" ? (
          <Button type="button" variant="rose" onClick={() => ask("hold")}>
            Put order on hold
          </Button>
        ) : null
      }
    >
      <Section title="Order">
        <FactList
          columns={3}
          items={[
            [
              "Order",
              <RecordLink to={`/orders/${order.orderId}`} right="orders:read">
                {shortId(order.orderId)}
              </RecordLink>,
            ],
            ["Can be paid from", formatWhen(order.payableFrom)],
            [
              "Payment",
              order.paymentId ? (
                <RecordLink to={`/payouts/payments/${order.paymentId}`}>
                  {order.reference ?? "Open payment"}
                </RecordLink>
              ) : null,
            ],
            ["Discount that MedMate pays", money(order.medmateDiscount)],
          ]}
        />
      </Section>
      <Section title="Why it is this amount" flush>
        <EntryTable
          caption="Why it is this amount"
          entries={entries}
          sum={sum}
          pharmacyId={pharmacyId}
          more={
            payer && !request
              ? [
                  {
                    key: "act",
                    header: <span className="sr-only">Actions</span>,
                    align: "right",
                    render: (entry) =>
                      entry.kind === "manual" ? (
                        <Button
                          type="button"
                          size="sm"
                          variant="line"
                          aria-label={`Take back the correction of ${money(entry.parts.amount)}`}
                          onClick={() => ask(entry)}
                        >
                          Take back
                        </Button>
                      ) : null,
                  },
                ]
              : []
          }
        />
      </Section>
      {asked === "hold" ? (
        <ReasonDialog
          area="payout_hold"
          title="Put this order on hold?"
          confirm="Put on hold"
          tone="danger"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) =>
            void change(
              () => payoutsService.hold(pharmacyId, id, reason),
              "The order is on hold.",
            ).then((done) => done && close())
          }
        >
          {hold ? <p className="m-0">{STRICTER}</p> : null}
          <p className="m-0">
            The order stays out of every payment until the hold is released. A payment with this
            order that was not sent yet is withdrawn.
          </p>
        </ReasonDialog>
      ) : null}
      {asked && asked !== "hold" ? (
        <CorrectionDialog
          wrong={asked === "correct" ? null : asked}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(amount, reason) =>
            void change(
              () =>
                payoutsService.correct(pharmacyId, {
                  payoutId: id,
                  correctsId: asked === "correct" ? null : asked.id,
                  amount,
                  ...reason,
                }),
              sentNotice,
            ).then((done) => done && close())
          }
        />
      ) : null}
    </RecordPage>
  );
}
