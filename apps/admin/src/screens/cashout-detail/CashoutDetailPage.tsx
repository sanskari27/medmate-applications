import { useParams } from "react-router-dom";
import { Button, Text } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { ApprovalDialog } from "@/components/molecules/ApprovalDialog";
import { MaskedValue } from "@/components/molecules/MaskedValue";
import { Notice } from "@/components/molecules/Notice";
import { PaidDialog } from "@/components/molecules/PaidDialog";
import { PlainTable } from "@/components/molecules/PlainTable";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import { RecordLink } from "@/components/molecules/RecordLink";
import { RequestLink } from "@/components/molecules/RequestLink";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { cashoutColumns, LoadedRecord, RecordPage } from "@/components/organisms";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import { useRecordAction } from "@/libs/hooks/useRecordAction";
import type { ApprovalReceipt } from "@/libs/types/approvals";
import type { CashoutDetail } from "@/libs/types/riderCash";
import { failText, limitText, sentNotice } from "@/libs/utils/approvals/model";
import { maskText } from "@/libs/utils/maskText";
import { formatWhen, money } from "@/libs/utils/orders/model";
import {
  cashoutStep,
  cashoutView,
  referenceText,
  riderName,
  stepLabel,
} from "@/libs/utils/riderCash/model";
import { riderCashService } from "@/services/riderCash";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { fetchCashout, selectCashout } from "@/store/slices/riderCash";

const BACK = { to: "/cash-outs", label: "Cash-outs" };

type Step = "ask" | "sent" | "paid" | "reject" | "failed";

export function CashoutDetailPage() {
  const { cashoutId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectCashout);
  const reload = useLoad(() => dispatch(fetchCashout(cashoutId)), cashoutId);
  return (
    <LoadedRecord
      title="Cash-out"
      back={BACK}
      state={detail}
      arg={cashoutId}
      loading="Loading cash-out"
      failed="Could not open this cash-out"
      onRetry={reload}
    >
      {(data) => <CashoutRecord key={data.cashout.id} detail={data} />}
    </LoadedRecord>
  );
}

function CashoutRecord({ detail }: { detail: CashoutDetail }) {
  const { cashout: row, steps, sameAccount, failing, secondToFail, newDebt, earlier } = detail;
  const { id, status } = row;
  const name = riderName(row);
  const total = money(row.amount);
  const upi = row.payoutKind === "upi";
  const masked = maskText(upi ? row.upiId : row.accountNumber);
  const to = `${name}, ${total}. ${upi ? "UPI id" : "Account"}: ${masked || "not known"}`;
  const debt = newDebt
    ? `After this request ${money(newDebt)} of missing cash became a debt of the rider. Decide first if this cash-out is still right.`
    : null;
  const waits = status === "requested";
  const next = waits ? cashoutStep(row) : null;
  const paid = status === "paid";
  const payer = useCan()("payouts:act");
  const action = useRecordAction(fetchCashout, selectCashout, id);
  const { busy, error, notice, change } = action;
  // What the person decides about: the state, the way to pay it, and an open request.
  const { asked, ask, close, problem } = useAsked<Step>(action, () => [
    status,
    next,
    failing,
    newDebt,
  ]);

  async function run(work: () => Promise<unknown>, done: string) {
    const saved = await change(work, (result) => {
      const receipt = (result as { approval?: ApprovalReceipt | null } | null)?.approval;
      return receipt ? sentNotice(receipt) : done;
    });
    if (saved) close();
  }

  function button(step: Step, label: string, variant?: "rose") {
    return (
      <Button type="button" variant={variant} onClick={() => ask(step)}>
        {label}
      </Button>
    );
  }

  const facts: Fact[] = [
    [
      "Rider",
      <RecordLink to={`/riders/${row.accountId}`} right="rider-bank:read">
        {name}
      </RecordLink>,
    ],
    ["Amount", total],
    ...(upi ? [] : ([["Account holder", row.accountHolder]] satisfies Fact[])),
    [
      upi ? "UPI id" : "Account number",
      <MaskedValue
        name={`${upi ? "UPI id" : "account number"} of ${name}`}
        masked={masked}
        right="payouts:read"
        reveal={(reason) => riderCashService.number(id, reason)}
      />,
    ],
    ...(upi ? [] : ([["IFSC", row.ifsc]] satisfies Fact[])),
    ["Reference of the bank", referenceText(row)],
    ["Day at the bank", row.paidOn && formatWhen(row.paidOn)],
    ["Reason", [detail.reason, detail.note].filter(Boolean).join(". ")],
  ];

  return (
    <RecordPage
      title={`Cash-out of ${name}`}
      back={BACK}
      status={<StatusPill {...cashoutView(row)} />}
      sub={`${total}, asked for on ${formatWhen(row.createdAt)}`}
      notice={notice}
      error={problem}
      warnings={
        <>
          {next === "call" ? (
            <Notice tone="warn">
              The rider changed the bank details. Call the rider and confirm them first.{" "}
              <RecordLink to={`/riders/${row.accountId}`} right="rider-bank:read">
                Open rider
              </RecordLink>
            </Notice>
          ) : null}
          {next === "refused" ? (
            <Notice tone="bad">
              These bank details were refused. Reject this cash-out, so that the rider can ask
              again.
            </Notice>
          ) : null}
          {next === "wait" ? (
            <Notice tone="info">
              An admin must approve this cash-out before it can be sent.{" "}
              <RequestLink id={row.approvalId!} own={row.mine} />
            </Notice>
          ) : null}
          {next === "ask" ? (
            <Notice tone="info">
              This is more than {limitText(detail.onePerson)}, so an admin must approve it first.
            </Notice>
          ) : null}
          {status === "sent" ? (
            <Notice tone="warn">
              {detail.sentByMe
                ? "You marked this as sent, so you make the transfer, and only once. Look at the bank first if you are not sure that you made it."
                : `${row.by ?? "Somebody"} marked this as sent. Only the person who marked it makes the transfer, so do not send this amount. Look at the bank before you do anything else.`}
            </Notice>
          ) : null}
          {waits && debt ? <Notice tone="warn">{debt}</Notice> : null}
          {sameAccount.length > 0 ? (
            <Notice tone="warn">
              The same account also receives the cash-outs of {sameAccount.join(", ")}. They count
              together for the limit of one person.
            </Notice>
          ) : null}
          {failing ? (
            <Notice tone="warn">
              Somebody asked to return this money to the wallet. An admin decides it.{" "}
              <RequestLink id={failing} own={detail.failingMine} />
            </Notice>
          ) : null}
          {detail.told ? <Notice tone="info">The rider read: {detail.told}</Notice> : null}
        </>
      }
      actions={
        !payer
          ? null
          : next === "pay"
            ? button("sent", "Mark as sent")
            : next === "ask"
              ? button("ask", "Send for approval")
              : status === "sent"
                ? button("paid", "Mark as paid")
                : null
      }
      danger={
        !payer
          ? null
          : waits
            ? button("reject", "Reject", "rose")
            : (status === "sent" || paid) && !failing
              ? button("failed", paid ? "Return the money" : "Transfer failed", "rose")
              : null
      }
    >
      <Section title="Where the money goes">
        <FactList columns={3} items={facts} />
      </Section>
      <Section
        title="Wallet and cash"
        action={<RecordLink to={`/rider-cash/${row.accountId}`}>Open cash</RecordLink>}
      >
        <FactList
          columns={3}
          items={[
            ["Wallet before this cash-out", money(detail.walletBefore)],
            ["Wallet after this cash-out", money(detail.walletAfter)],
            ["Wallet now", money(detail.wallet)],
            ["MedMate's cash still held", money(detail.held)],
            ["Owes MedMate", money(detail.owed)],
          ]}
        />
      </Section>
      <Section title="What happened">
        <ol className="m-0 grid list-none gap-2 p-0 text-[13.5px]">
          {steps.map((step) => (
            <li key={step.step} className="border-l-2 border-line-2 pl-2.5">
              <b className="text-ink">{stepLabel(step.step)}</b>
              {step.by ? ` by ${step.by}` : ""},{" "}
              <time dateTime={step.at} className="whitespace-nowrap">
                {formatWhen(step.at)}
              </time>
            </li>
          ))}
        </ol>
      </Section>
      <Section title="Other cash-outs of this rider, the last 10" flush={earlier.length > 0}>
        {earlier.length > 0 ? (
          <PlainTable
            caption="Other cash-outs of this rider, the last 10"
            columns={cashoutColumns}
            rows={earlier}
            rowKey={(other) => other.id}
          />
        ) : (
          <Text className="text-[13.5px] text-muted">This is the only one.</Text>
        )}
      </Section>
      {asked === "ask" ? (
        <ApprovalDialog
          action={{ type: "cashout.pay", receiverId: row.accountId, amount: row.amount }}
          title="Send this cash-out for approval?"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) =>
            void run(async () => ({ approval: await riderCashService.ask(id, reason) }), "")
          }
        >
          <p className="m-0">
            {total} to {name}. It can be sent after the approval.
          </p>
        </ApprovalDialog>
      ) : null}
      {asked === "sent" ? (
        <ActionDialog
          title="Mark this cash-out as sent?"
          confirm="Mark as sent"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={() =>
            void run(
              () => riderCashService.sent(id),
              "Marked as sent. Make the transfer now, and mark it as paid when the bank shows it.",
            )
          }
        >
          <p className="m-0">
            Cash-out to <b>{to}</b>.
          </p>
          {debt ? <Notice tone="warn">{debt}</Notice> : null}
          <p className="m-0">
            Do this first, and then transfer {total} to {name}. Everybody else then sees that you
            make this transfer, so nobody makes it a second time.
          </p>
        </ActionDialog>
      ) : null}
      {asked === "paid" ? (
        <PaidDialog
          what="cash-out"
          to={to}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={({ reference, paidOn }) =>
            void run(
              () => riderCashService.paid(id, { reference, paidOn }),
              `${total} to ${name} is marked as paid. The rider gets the reference.`,
            )
          }
        />
      ) : null}
      {asked === "reject" ? (
        <ReasonDialog
          area="cashout_reject"
          title="Reject this cash-out?"
          confirm="Reject cash-out"
          tone="danger"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) =>
            void run(
              () => riderCashService.reject(id, reason),
              `Rejected. ${total} is back in the wallet of ${name}.`,
            )
          }
        >
          <p className="m-0">
            Nothing is paid. {total} goes back to the wallet of {name}, who can ask again.
          </p>
        </ReasonDialog>
      ) : null}
      {asked === "failed" ? (
        <ReasonDialog
          area="money_correction"
          title={paid ? "Return this money to the wallet?" : "Did this transfer fail?"}
          confirm={secondToFail ? "Send for approval" : "Transfer failed"}
          tone="danger"
          secondPerson={failText(secondToFail)}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) =>
            void run(
              () => riderCashService.failed(id, reason),
              `The transfer failed. ${total} is back in the wallet of ${name}.`,
            )
          }
        >
          <p className="m-0">
            Look at the bank first. Continue only when no transfer was made, or when the bank
            confirms that the money did not arrive or came back.
          </p>
          <p className="m-0">
            {total} then goes back to the wallet of {name}, who can ask again. This transfer still
            counts for the limit of one person on the day it was sent.
          </p>
        </ReasonDialog>
      ) : null}
    </RecordPage>
  );
}
