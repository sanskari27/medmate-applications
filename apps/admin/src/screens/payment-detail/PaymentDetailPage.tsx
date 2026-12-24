import { useParams } from "react-router-dom";
import { Button } from "@medmate/ui";
import { AccountNumber } from "@/components/molecules/AccountNumber";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { ApprovalDialog } from "@/components/molecules/ApprovalDialog";
import { Notice } from "@/components/molecules/Notice";
import { PaidDialog } from "@/components/molecules/PaidDialog";
import { ReasonDialog } from "@/components/molecules/ReasonDialog";
import { RecordLink } from "@/components/molecules/RecordLink";
import { RequestLink } from "@/components/molecules/RequestLink";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { EntryTable, LoadedRecord, RecordPage } from "@/components/organisms";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import { useRecordAction } from "@/libs/hooks/useRecordAction";
import type { ApprovalReceipt } from "@/libs/types/approvals";
import type { PaymentDetail } from "@/libs/types/payouts";
import { failText, sentNotice } from "@/libs/utils/approvals/model";
import { formatWhen, money } from "@/libs/utils/orders/model";
import {
  accountText,
  canSend,
  FAILED_WHEN,
  newBankText,
  paymentView,
  shopName,
  stepLabel,
} from "@/libs/utils/payouts/model";
import { payoutsService } from "@/services/payouts";
import { useAppDispatch, useAppSelector } from "@/store";
import { selectSession, useCan } from "@/store/slices/auth";
import { fetchPayment, selectPayment } from "@/store/slices/payouts";

const BACK = { to: "/payouts/payments", label: "Pharmacy payments" };

type Step = "ask" | "sent" | "paid" | "withdraw" | "failed";

export function PaymentDetailPage() {
  const { paymentId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectPayment);
  const reload = useLoad(() => dispatch(fetchPayment(paymentId)), paymentId);
  return (
    <LoadedRecord
      title="Payment"
      back={BACK}
      state={detail}
      arg={paymentId}
      loading="Loading payment"
      failed="Could not open this payment"
      onRetry={reload}
    >
      {(data) => <PaymentRecord key={data.payment.id} detail={data} />}
    </LoadedRecord>
  );
}

function PaymentRecord({ detail }: { detail: PaymentDetail }) {
  const { payment, account, entries, sum, warnings, history, request } = detail;
  const { failRequest, secondToFail } = detail;
  const { id, status, approval } = payment;
  const name = shopName(payment.pharmacy);
  const total = money(payment.total);
  const payer = useCan()("payouts:act");
  const me = useAppSelector(selectSession)!.account.id;
  const action = useRecordAction(fetchPayment, selectPayment, id);
  const { busy, error, notice, change } = action;
  const { asked, ask, close, problem } = useAsked<Step>(action, () => [
    status,
    approval,
    failRequest,
    payment.newBank,
  ]);
  const newBank = newBankText(payment);
  const stoppable = status === "prepared" || status === "approved";

  async function run(work: () => Promise<ApprovalReceipt | null>, done: string) {
    if (await change(work, (receipt) => (receipt ? sentNotice(receipt) : done))) close();
  }

  const facts: Fact[] = [
    ["Pharmacy", <RecordLink to={`/payouts/shops/${payment.pharmacyId}`}>{name}</RecordLink>],
    ["Amount", total],
    ...(account
      ? ([
          ...(account.kind === "bank"
            ? ([["Account holder", account.holder]] satisfies Fact[])
            : []),
          [
            account.kind === "bank" ? "Account number" : "UPI id",
            <AccountNumber
              account={account}
              pharmacyId={payment.pharmacyId}
              pharmacy={payment.pharmacy}
            />,
          ],
          ...(account.kind === "bank" ? ([["IFSC", account.ifsc]] satisfies Fact[]) : []),
        ] satisfies Fact[])
      : ([["Account", "Not known"]] satisfies Fact[])),
    ["Reference of the bank", payment.reference],
    ["Day at the bank", payment.paidOn && formatWhen(payment.paidOn)],
  ];

  function button(step: Step, label: string, variant?: "line" | "rose") {
    return (
      <Button type="button" variant={variant} onClick={() => ask(step)}>
        {label}
      </Button>
    );
  }

  return (
    <RecordPage
      title={`Payment to ${name}`}
      back={BACK}
      status={<StatusPill {...paymentView(payment)} />}
      sub={`${total}, prepared by ${payment.preparedBy ?? "nobody on record"} on ${formatWhen(payment.preparedAt)}`}
      notice={notice}
      error={problem}
      warnings={
        <>
          {approval === "waiting" ? (
            <Notice tone="info">
              An admin must approve this payment before it can be sent.{" "}
              {request ? <RequestLink id={request.id} own={request.askedById === me} /> : null}
            </Notice>
          ) : null}
          {status === "prepared" && approval === "missing" ? (
            <Notice tone="warn">
              The last request was not approved, so this payment cannot be sent. Ask again, or
              withdraw the payment. {request?.note}
            </Notice>
          ) : null}
          {status === "sent" ? (
            <Notice tone="warn">
              The transfer may be on its way. Look at the bank before you do anything else, and
              never send this amount a second time.
            </Notice>
          ) : null}
          {newBank ? <Notice tone="bad">{newBank}</Notice> : null}
          {failRequest ? (
            <Notice tone="warn">
              Somebody asked to mark this payment as failed. An admin decides it.{" "}
              <RequestLink id={failRequest} />
            </Notice>
          ) : null}
          {warnings.map((warning) => (
            <Notice key={warning.text + warning.at} tone="warn">
              {warning.text}
              {warning.at ? ` Date: ${formatWhen(warning.at)}.` : null}
            </Notice>
          ))}
        </>
      }
      actions={
        !payer
          ? null
          : canSend(payment)
            ? button("sent", "Mark as sent")
            : status === "sent"
              ? button("paid", "Mark as paid")
              : status === "prepared" && approval === "missing"
                ? button("ask", "Send for approval")
                : null
      }
      danger={
        !payer
          ? null
          : stoppable
            ? button("withdraw", "Withdraw payment", "rose")
            : (status === "sent" || status === "paid") && !failRequest
              ? button("failed", "Mark as failed", "rose")
              : null
      }
    >
      <Section title="Where the money goes">
        <FactList columns={3} items={facts} />
      </Section>
      <Section title="Why it is this amount" flush>
        <EntryTable
          caption="Why it is this amount"
          entries={entries}
          sum={sum}
          pharmacyId={payment.pharmacyId}
        />
      </Section>
      <Section title="What happened">
        <ol className="m-0 grid list-none gap-2 p-0 text-[13.5px]">
          {history.map((row) => (
            <li key={row.step} className="border-l-2 border-line-2 pl-2.5">
              <b className="text-ink">{stepLabel(row.step)}</b>
              {row.by ? ` by ${row.by}` : ""},{" "}
              <time dateTime={row.at} className="whitespace-nowrap">
                {formatWhen(row.at)}
              </time>
              {row.note ? <span className="block text-muted">{row.note}</span> : null}
            </li>
          ))}
        </ol>
      </Section>
      {asked === "sent" ? (
        <ActionDialog
          title="Mark this payment as sent?"
          confirm="Mark as sent"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={() =>
            void run(
              () => payoutsService.sent(id),
              "Marked as sent. Make the transfer now, and mark it as paid when the bank shows it.",
            )
          }
        >
          <p className="m-0">
            Do this first, and then transfer {total} to {name}. From now on nobody can prepare these
            orders again, so they cannot be paid twice.
          </p>
        </ActionDialog>
      ) : null}
      {asked === "paid" ? (
        <PaidDialog
          what="payment"
          to={`${name}. Account: ${account ? accountText(account) : "not known"}`}
          newBank={newBank}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(body) =>
            void run(() => payoutsService.paid(id, body), `${total} to ${name} is marked as paid.`)
          }
        />
      ) : null}
      {asked === "withdraw" ? (
        <ActionDialog
          title="Withdraw this payment?"
          confirm="Withdraw payment"
          tone="danger"
          reason={{ limit: 500 }}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) =>
            void run(
              () => payoutsService.withdraw(id, reason),
              "The payment is withdrawn. Its orders are due again.",
            )
          }
        >
          <p className="m-0">
            Only when nobody has made the transfer. The orders are due again, and the payment stays
            in the list.
          </p>
        </ActionDialog>
      ) : null}
      {asked === "failed" ? (
        <ReasonDialog
          area="money_correction"
          title="Mark this payment as failed?"
          confirm={secondToFail ? "Send for approval" : "Mark as failed"}
          tone="danger"
          secondPerson={failText(secondToFail)}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) =>
            void run(
              () => payoutsService.failed(id, reason),
              "The payment is marked as failed. Its orders are due again.",
            )
          }
        >
          <p className="m-0">
            {FAILED_WHEN} The orders are due again after that, and {total} can be paid a second
            time.
          </p>
          <p className="m-0">
            The failed transfer still counts for the limit of one person on the day it was sent. So
            an admin may have to approve the next payment.
          </p>
        </ReasonDialog>
      ) : null}
      {asked === "ask" ? (
        <ApprovalDialog
          action={{ type: "payout.pay", receiverId: payment.pharmacyId, amount: payment.total }}
          title="Send this payment for approval?"
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) => void run(() => payoutsService.askAgain(id, reason), "")}
        >
          <p className="m-0">
            {total} to {name}. It can be sent after the approval.
          </p>
        </ApprovalDialog>
      ) : null}
    </RecordPage>
  );
}
