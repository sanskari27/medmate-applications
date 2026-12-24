import { useParams } from "react-router-dom";
import { Button } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { Notice } from "@/components/molecules/Notice";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import { RecordLink } from "@/components/molecules/RecordLink";
import { StatusPill } from "@/components/molecules/StatusPill";
import { LoadedRecord, RecordPage } from "@/components/organisms";
import { useAsked } from "@/libs/hooks/useAsked";
import { STRICTER, useHoldable } from "@/libs/hooks/useHoldable";
import { useLoad } from "@/libs/hooks/useLoad";
import { useRecordAction } from "@/libs/hooks/useRecordAction";
import type { BankState, PayoutHold, ShopDetail } from "@/libs/types/payouts";
import { sentNotice } from "@/libs/utils/approvals/model";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { bankView, holdText, shopName } from "@/libs/utils/payouts/model";
import { payoutsService } from "@/services/payouts";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchShop, selectShop } from "@/store/slices/payouts";
import { ShopBank } from "./components/ShopBank";
import { ShopOrders } from "./components/ShopOrders";
import { ShopOverview } from "./components/ShopOverview";
import { ShopStatement } from "./components/ShopStatement";

const BACK = { to: "/payouts", label: "Payouts" };

/** The open question: about the pharmacy, its bank details, or one hold to release. */
type Asked = "hold" | "record" | "confirm" | "refuse" | PayoutHold;

export type ShopPart = {
  shop: ShopDetail;
  action: ReturnType<typeof useRecordAction>;
  asked: Asked | null;
  ask: (what: Asked) => void;
  close: () => void;
};

export function ShopPayoutsPage() {
  const { pharmacyId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectShop);
  const reload = useLoad(() => dispatch(fetchShop(pharmacyId)), pharmacyId);
  return (
    <LoadedRecord
      title="Payouts of a pharmacy"
      back={BACK}
      state={detail}
      arg={pharmacyId}
      loading="Loading payouts"
      failed="Could not open the payouts of this pharmacy"
      onRetry={reload}
    >
      {(data) => <ShopRecord key={data.pharmacyId} shop={data} />}
    </LoadedRecord>
  );
}

function bankState({ bank }: ShopDetail): BankState {
  if (bank.some((row) => row.state === "waiting")) return "waiting";
  return bank.some((row) => row.state === "confirmed") ? "ready" : "missing";
}

function ShopRecord({ shop }: { shop: ShopDetail }) {
  const id = shop.pharmacyId;
  const name = shopName(shop.pharmacy);
  const action = useRecordAction(fetchShop, selectShop, id);
  const { busy, error, notice, change } = action;
  const { asked, ask, close, problem } = useAsked<Asked>(action, () => [
    shop.holds.map((row) => [row.id, row.releasedAt, row.request]),
    shop.bank.map((row) => [row.account.id, row.state, row.request]),
  ]);
  const onHold = shop.holds.some((row) => !row.payoutId && !row.releasedAt);
  const staffHold = shop.holds.find(
    (row) => !row.payoutId && !row.releasedAt && row.source === "staff",
  );
  const holdable = useHoldable()(staffHold);
  const bank = bankState(shop);

  return (
    <RecordPage
      title={`Payouts of ${name}`}
      back={BACK}
      status={<StatusPill {...bankView(bank)} />}
      sub={
        <RecordLink to={`/pharmacies/${id}`} right="pharmacies:read">
          Open pharmacy
        </RecordLink>
      }
      notice={notice}
      error={problem}
      warnings={
        <>
          {onHold ? (
            <Notice tone="warn">
              This pharmacy is on hold, so nothing is paid until the hold is released.
            </Notice>
          ) : null}
          {bank === "ready" ? null : (
            <Notice tone="warn">
              {bank === "missing"
                ? "Bank details missing. Record them with a proof on the tab Bank details."
                : "New bank details are on hold. Nothing is paid before a call and an admin confirm them."}
            </Notice>
          )}
          {shop.due?.owesSince ? (
            <Notice tone="warn">
              This pharmacy owes MedMate {money(shop.due.owes)} since{" "}
              {formatWhen(shop.due.owesSince)}. New orders cover it before anything is paid.
            </Notice>
          ) : null}
        </>
      }
      danger={
        holdable ? (
          <Button type="button" variant="rose" onClick={() => ask("hold")}>
            Put pharmacy on hold
          </Button>
        ) : null
      }
      tabs={[
        {
          id: "overview",
          label: "Overview",
          content: <ShopOverview shop={shop} onRelease={ask} />,
        },
        { id: "orders", label: "Orders", content: <ShopOrders pharmacyId={id} /> },
        { id: "statement", label: "Statement", content: <ShopStatement pharmacyId={id} /> },
        {
          id: "bank",
          label: "Bank details",
          content: <ShopBank shop={shop} action={action} asked={asked} ask={ask} close={close} />,
        },
      ]}
    >
      {asked === "hold" ? (
        <ReasonDialog
          area="payout_hold"
          title={`Put all payouts of ${name} on hold?`}
          confirm="Put on hold"
          tone="danger"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) =>
            void change(() => payoutsService.hold(id, null, reason), `${name} is on hold.`).then(
              (done) => done && close(),
            )
          }
        >
          {staffHold ? <p className="m-0">{STRICTER}</p> : null}
          <p className="m-0">
            Nothing is paid to this pharmacy until the hold is released. A payment that was not sent
            yet is withdrawn.
          </p>
        </ReasonDialog>
      ) : null}
      {typeof asked === "object" && asked ? (
        <ActionDialog
          title="Release this hold?"
          confirm={asked.strict ? "Send for approval" : "Release hold"}
          secondPerson={
            asked.strict ? "An admin decides this. Nothing changes before that." : undefined
          }
          reason={{ limit: 500 }}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) =>
            void change(
              () => payoutsService.release(asked.id, reason),
              (receipt) => (receipt ? sentNotice(receipt) : "The hold is released."),
            ).then((done) => done && close())
          }
        >
          <p className="m-0">{holdText(asked)}. The next payment can contain this money again.</p>
        </ActionDialog>
      ) : null}
    </RecordPage>
  );
}
