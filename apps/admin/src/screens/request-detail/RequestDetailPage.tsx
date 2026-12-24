import { useState } from "react";
import { useParams } from "react-router-dom";
import { Button } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { BankProof } from "@/components/molecules/BankProof";
import { MaskedValue } from "@/components/molecules/MaskedValue";
import { Notice } from "@/components/molecules/Notice";
import { PlainTable } from "@/components/molecules/PlainTable";
import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { WhyList } from "@/components/molecules/WhyList";
import { LoadedRecord, Receiver, RecordPage, requestColumns } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import { useLoad } from "@/libs/hooks/useLoad";
import { useQueueNext } from "@/libs/hooks/useQueueNext";
import { useReloadAt } from "@/libs/hooks/useReloadAt";
import type { Right } from "@/libs/types";
import type { ApprovalDetail, ApprovalRequest, ApprovalSheet } from "@/libs/types/approvals";
import { paidOn, sheetValue, stateView } from "@/libs/utils/approvals/model";
import { recordTarget } from "@/libs/utils/audit/model";
import { formatWhen, money, shortId } from "@/libs/utils/orders/model";
import { approvalsService } from "@/services/approvals";
import { payoutsService } from "@/services/payouts";
import { riderCashService } from "@/services/riderCash";
import { usersService } from "@/services/users";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  decideApproval,
  fetchApproval,
  selectApproval,
  type ApprovalDecision,
} from "@/store/slices/approvals";
import { selectSession, useCan } from "@/store/slices/auth";

const ALL = { to: "/approvals", label: "Approvals" };
const MINE = { to: "/my-requests", label: "My requests" };

const ASK: Record<ApprovalDecision, { title: string; confirm: string; done: string }> = {
  approve: {
    title: "Approve this request?",
    confirm: "Approve request",
    done: "The request is approved.",
  },
  reject: {
    title: "Reject this request?",
    confirm: "Reject request",
    done: "The request is rejected.",
  },
  withdraw: {
    title: "Withdraw this request?",
    confirm: "Withdraw request",
    done: "The request is withdrawn.",
  },
};

export function RequestDetailPage() {
  const { requestId = "" } = useParams();
  const dispatch = useAppDispatch();
  const detail = useAppSelector(selectApproval);
  const back = useCan()("approvals:act") ? ALL : MINE;
  const reload = useLoad(() => dispatch(fetchApproval(requestId)), requestId);
  const open = detail.data?.request.state === "waiting" ? detail.data : null;
  // The first time at which this page would show something that is over.
  useReloadAt(
    reload,
    open &&
      [open.held?.until, open.request.runsAt, open.request.expiresAt].filter(Boolean).sort()[0],
  );
  return (
    <LoadedRecord
      title="Request"
      back={back}
      state={detail}
      arg={requestId}
      loading="Loading request"
      failed="Could not open this request"
      onRetry={reload}
    >
      {(data) => <RequestRecord detail={data} back={back} />}
    </LoadedRecord>
  );
}

function StateNotice({ row, own, admin }: { row: ApprovalRequest; own: boolean; admin: boolean }) {
  const pay = paidOn(row);
  if (row.state === "waiting") {
    const until = formatWhen(row.runsAt ?? row.expiresAt);
    if (row.runsAt) {
      return (
        <Notice tone="warn">
          {own
            ? "You are the only active admin, so nobody else can approve this. It runs"
            : "There was only one active admin when this was asked for. You are an admin too, so decide it now. If nobody does, it can still run"}{" "}
          by itself on {until}, unless it is withdrawn before.
        </Notice>
      );
    }
    return (
      <Notice tone="info">
        {own
          ? `${admin ? "Another admin" : "An admin"} must decide this, because you asked for it. Nothing happens before that. `
          : ""}
        It expires on {until} if nobody decides it.
      </Notice>
    );
  }
  if (row.state === "approved") {
    return pay ? (
      <Notice tone="info">
        The payment can be sent now. After that, finance marks it as paid on the page{" "}
        <RecordLink to={pay.to} right="payouts:act" className="text-inherit underline">
          {pay.page}
        </RecordLink>
        .
      </Notice>
    ) : null;
  }
  if (row.state === "expired") {
    return (
      <Notice tone="info">
        Nobody decided this before {formatWhen(row.expiresAt)}. Nothing was changed.
      </Notice>
    );
  }
  if (!row.note) return null;
  return (
    <Notice tone="bad">
      <strong>{stateView(row.state).label}.</strong> {row.note}
    </Notice>
  );
}

type SheetFactRow = ApprovalSheet["facts"][number];

type NumberRoute = {
  right: Right;
  /** Whose number it is, when the request names no receiver. */
  whose: string;
  reveal: (
    row: ApprovalRequest,
    reason: string,
    fact: SheetFactRow,
    pharmacyId: string,
  ) => Promise<string>;
};

/** Which route gives the full number, by the type of the request. Without one there is no "Show". */
const NUMBERS: Record<string, NumberRoute> = {
  "payout.pay": {
    right: "payouts:read",
    whose: "the pharmacy",
    reveal: (row, reason, fact) => payoutsService.number(row.receiverId!, fact.recordId!, reason),
  },
  "pharmacy.bank": {
    right: "payouts:read",
    whose: "the pharmacy",
    reveal: (_, reason, fact, pharmacyId) =>
      payoutsService.number(pharmacyId, fact.recordId!, reason),
  },
  "cashout.pay": {
    right: "payouts:read",
    whose: "the receiver",
    reveal: (row, reason) => riderCashService.number(row.targetId, reason),
  },
  "admin.create": {
    right: "staff:act",
    whose: "the new admin",
    // The account does not exist yet, so the number is read from the request.
    reveal: (row, reason) => usersService.requestNumber(row.id, reason),
  },
  "admin.enable": {
    right: "staff:act",
    whose: "the admin",
    reveal: (row, reason) => usersService.number(row.targetId, reason),
  },
};

/** The records behind the facts of a request about a pharmacy. */
function records(facts: SheetFactRow[]) {
  const pharmacy = facts.find((fact) => fact.kind === "pharmacy");
  return {
    pharmacyId: pharmacy?.recordId ?? "",
    pharmacy: pharmacy?.value ?? null,
    bankId: facts.find((fact) => fact.kind === "number")?.recordId ?? "",
  };
}

function SheetFact({
  row,
  fact,
  pharmacyId,
}: {
  row: ApprovalRequest;
  fact: SheetFactRow;
  pharmacyId: string;
}) {
  if (fact.kind === "pharmacy") {
    return (
      <RecordLink to={`/payouts/shops/${fact.recordId}`} right="payouts:read">
        {fact.value ?? "Open pharmacy"}
      </RecordLink>
    );
  }
  if (fact.kind === "rider") {
    return (
      <RecordLink to={`/rider-cash/${fact.recordId}`} right="payouts:read">
        {fact.value ?? "Open rider"}
      </RecordLink>
    );
  }
  const number = fact.kind === "number" ? NUMBERS[row.type] : undefined;
  if (!number) return sheetValue(fact.kind, fact.value);
  return (
    <MaskedValue
      name={`${fact.label === "UPI id" ? fact.label : fact.label.toLowerCase()} of ${row.receiver ?? number.whose}`}
      masked={fact.value}
      right={number.right}
      reveal={(reason) => number.reveal(row, reason, fact, pharmacyId)}
    />
  );
}

function outcome(decision: ApprovalDecision, row: ApprovalRequest) {
  if (decision === "reject")
    return `${row.askedBy ?? "The person who asked"} reads your reason. Nothing is changed.`;
  if (decision === "withdraw") return "Nothing is changed. You can ask again later.";
  const what = row.amount
    ? `${row.title}: ${money(row.amount)} to ${row.receiver ?? "this receiver"}.`
    : `${row.title}.`;
  return `${what} ${paidOn(row) ? "Finance can then send the money." : "This happens at once."}`;
}

function RequestRecord({ detail, back }: { detail: ApprovalDetail; back: typeof ALL }) {
  const { request: row, why, sheet, earlier, held } = detail;
  const me = useAppSelector(selectSession)!.account.id;
  const admin = useCan()("approvals:act");
  const dispatch = useAppDispatch();
  const action = useAction("Could not save this decision");
  const { busy, error, notice, run } = action;
  const {
    asked: open,
    ask,
    close,
    problem,
  } = useAsked<ApprovalDecision>(action, (decision) =>
    // A live fact, such as the cash a rider holds, must not drop the typed reason of a rejection.
    decision === "approve"
      ? [row.state, sheet.facts, sheet.changes, sheet.warnings, held]
      : row.state,
  );
  const next = useQueueNext("/approvals", async () => {
    const page = await approvalsService.list({ page: 1, size: 25, state: "waiting" });
    // An admin cannot decide what the same admin asked for.
    return page.rows.filter((item) => item.askedById !== me).map((item) => item.id);
  });
  const own = row.askedById === me;
  const waiting = row.state === "waiting";
  const about = records(sheet.facts);
  const bank = row.type === "pharmacy.bank";
  // All later money goes to this account, so nobody approves it here without the proof.
  const [seen, setSeen] = useState("");
  const proofSeen = !bank || seen === row.id;

  async function decide(decision: ApprovalDecision, reason: string) {
    const done = await run(async () => {
      await dispatch(decideApproval({ id: row.id, decision, reason })).unwrap();
      if (decision !== "withdraw") await next(row.id, ASK[decision].done);
    }, ASK[decision].done);
    if (done) close();
  }

  const items = row.amount ? "Orders in this payment" : "Orders";
  const facts: Fact[] = [
    ...(row.amount
      ? ([
          ["Amount", money(row.amount)],
          ["Goes to", <Receiver row={row} />],
        ] satisfies Fact[])
      : []),
    ["Reason", row.reason],
    ...sheet.facts.map((fact): Fact => [
      fact.label,
      <SheetFact row={row} fact={fact} pharmacyId={about.pharmacyId} />,
    ]),
  ];

  return (
    <RecordPage
      title={row.title}
      back={back}
      status={<StatusPill {...stateView(row.state)} />}
      sub={[
        `Asked by ${own ? "you" : (row.askedBy ?? "a member of staff")} on ${formatWhen(row.askedAt)}`,
        row.decidedAt &&
          `Closed${row.decidedBy ? ` by ${row.decidedBy}` : ""} on ${formatWhen(row.decidedAt)}`,
      ]
        .filter(Boolean)
        .join(" · ")}
      notice={notice}
      error={problem}
      warnings={
        <>
          <StateNotice row={row} own={own} admin={admin} />
          {held && waiting && admin && !own ? <Notice tone="warn">{held.why}</Notice> : null}
          {proofSeen || !waiting || !admin || own || held ? null : (
            <Notice tone="warn">
              Open the proof and compare it with the account number. You can approve after that.
            </Notice>
          )}
          {sheet.warnings.map((warning) => (
            <Notice key={warning.text + warning.at} tone="warn">
              {warning.text}
              {warning.at ? ` Date: ${formatWhen(warning.at)}.` : null}
            </Notice>
          ))}
        </>
      }
      actions={
        waiting && admin && !own ? (
          <Button type="button" disabled={!!held || !proofSeen} onClick={() => ask("approve")}>
            Approve
          </Button>
        ) : null
      }
      danger={
        !waiting ? null : own ? (
          <Button type="button" variant="rose" onClick={() => ask("withdraw")}>
            Withdraw request
          </Button>
        ) : admin ? (
          <Button type="button" variant="rose" onClick={() => ask("reject")}>
            Reject
          </Button>
        ) : null
      }
    >
      <Section title="What was asked">
        <FactList columns={2} items={facts} />
      </Section>
      {bank ? (
        <Section title="Proof of the account">
          <BankProof key={about.bankId} {...about} onOpen={() => setSeen(row.id)} />
        </Section>
      ) : null}
      <Section title="Why a second person is needed">
        <WhyList why={why} amount={row.amount} at={row.askedAt} />
      </Section>
      {sheet.changes.length > 0 ? (
        <Section title="What changes" flush>
          <PlainTable
            caption="What changes"
            columns={[
              { key: "label", header: "Field", render: (line) => line.label },
              {
                key: "before",
                header: waiting ? "Now" : "Before",
                render: (line) => sheetValue(line.kind, line.before),
              },
              {
                key: "after",
                header: "New",
                cellClassName: "font-semibold text-ink",
                render: (line) => sheetValue(line.kind, line.after),
              },
            ]}
            rows={sheet.changes}
            rowKey={(line) => line.label}
          />
        </Section>
      ) : null}
      {sheet.items.length > 0 ? (
        <Section title={items} flush>
          <PlainTable
            caption={items}
            columns={[
              {
                key: "record",
                header: "Order",
                cellClassName: "whitespace-nowrap font-mono",
                render: (item) => (
                  <RecordLink {...recordTarget(item.recordType, item.recordId)!}>
                    {shortId(item.recordId)}
                  </RecordLink>
                ),
              },
              {
                key: "at",
                header: "Date",
                cellClassName: "whitespace-nowrap",
                render: (item) => <time dateTime={item.at}>{formatWhen(item.at)}</time>,
              },
              {
                key: "amount",
                header: "Amount",
                align: "right",
                cellClassName: "whitespace-nowrap tabular-nums",
                render: (item) => money(item.amount),
              },
            ]}
            rows={sheet.items}
            // An order and its return can be in one payment.
            rowKey={(item) => item.recordId + item.at + item.amount}
          />
        </Section>
      ) : null}
      <Section title="Earlier requests" flush={earlier.length > 0}>
        {earlier.length > 0 ? (
          <PlainTable
            caption="Earlier requests"
            columns={requestColumns(false)}
            rows={earlier}
            rowKey={(item) => item.id}
          />
        ) : (
          <p className="m-0 text-[13.5px] text-muted">
            {row.receiver
              ? `Nothing else was asked for ${row.receiver}.`
              : "Nobody asked for this before."}
          </p>
        )}
      </Section>
      {open ? (
        <ActionDialog
          title={ASK[open].title}
          confirm={ASK[open].confirm}
          tone={open === "approve" ? "plain" : "danger"}
          reason={open === "reject" ? { limit: 500 } : undefined}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) => void decide(open, reason)}
        >
          <p className="m-0">{outcome(open, row)}</p>
        </ActionDialog>
      ) : null}
    </RecordPage>
  );
}
