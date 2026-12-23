import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Button, ConfirmDialog, DataTable, Heading, Stack, Text } from "@medmate/ui";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  decideCashout,
  fetchCashouts,
  selectCashoutDecision,
  selectCashouts,
} from "@/store/slices/riderCash";
import { awaitingData } from "@/libs/types/asyncState";
import type { Cashout, CashoutDecision } from "@/libs/types/riderCash";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { problemMessage } from "@/libs/utils/problemMessage";

function destination(row: Cashout): string {
  const parts =
    row.payoutKind === "upi" ? [row.upiId] : [row.accountHolder, row.accountNumber, row.ifsc];
  return parts.filter(Boolean).join(" · ") || "No payout details";
}

export function CashoutQueue() {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectCashouts);
  const busy = useAppSelector(selectCashoutDecision).status === "loading";
  const [pending, setPending] = useState<{ row: Cashout; decision: CashoutDecision } | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  useEffect(() => {
    void dispatch(fetchCashouts());
  }, [dispatch]);
  const paying = pending?.decision === "paid";

  function ask(row: Cashout, decision: CashoutDecision) {
    setNotice(null);
    setFailure(null);
    setPending({ row, decision });
  }

  async function decide(row: Cashout, decision: CashoutDecision) {
    try {
      await dispatch(decideCashout({ id: row.id, decision })).unwrap();
      const result = decision === "paid" ? "marked as paid" : "rejected";
      setNotice(`Cash-out of ${money(row.amount)} ${result}.`);
    } catch (error) {
      setFailure(problemMessage(error, "Could not save this decision"));
    }
    setPending(null);
  }

  return (
    <Stack className="gap-3">
      <Heading level={3} className="text-[15px]">
        Cash-outs waiting
      </Heading>
      {notice ? <Text className="text-[13px] font-bold text-mid">{notice}</Text> : null}
      {failure ? <Text className="text-[12.5px] font-bold text-rose">{failure}</Text> : null}
      {list.status === "failed" ? (
        <Text className="text-[12.5px] font-bold text-rose">
          {problemMessage(list.error, "Could not load cash-outs")}
        </Text>
      ) : null}
      {awaitingData(list) ? <Text variant="muted">Loading cash-outs</Text> : null}
      {list.data ? (
        <DataTable
          rows={list.data.cashouts}
          rowKey={(row) => row.id}
          empty="No cash-outs are waiting."
          columns={[
            {
              key: "asked",
              header: "Asked",
              cellClassName: "whitespace-nowrap",
              render: (row) => <time dateTime={row.createdAt}>{formatWhen(row.createdAt)}</time>,
            },
            { key: "to", header: "Pay to", render: destination },
            {
              key: "rider",
              header: "Rider",
              render: (row) => (
                <Button variant="link" asChild>
                  <Link to={`/riders/${row.accountId}`}>{row.name ?? "Open rider"}</Link>
                </Button>
              ),
            },
            {
              key: "amount",
              header: "Amount",
              align: "right",
              cellClassName: "font-bold tabular-nums",
              render: (row) => money(row.amount),
            },
            {
              key: "action",
              header: "",
              align: "right",
              render: (row) => (
                <Stack direction="row" justify="end" className="gap-2">
                  <Button type="button" size="sm" onClick={() => ask(row, "paid")}>
                    Paid
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant="rose"
                    onClick={() => ask(row, "rejected")}
                  >
                    Reject
                  </Button>
                </Stack>
              ),
            },
          ]}
        />
      ) : null}
      {pending ? (
        <ConfirmDialog
          title={paying ? "Mark this cash-out as paid?" : "Reject this cash-out?"}
          body={
            paying
              ? `Continue only after you have sent ${money(pending.row.amount)} to ${destination(pending.row)}. This cannot be undone.`
              : `${money(pending.row.amount)} goes back to the rider's wallet. This cannot be undone.`
          }
          tone={paying ? "caution" : "danger"}
          busy={busy}
          onClose={() => setPending(null)}
        >
          <Button type="button" variant="ghost" disabled={busy} onClick={() => setPending(null)}>
            Go back
          </Button>
          <Button
            type="button"
            variant={paying ? "gold" : "rose"}
            disabled={busy}
            onClick={() => void decide(pending.row, pending.decision)}
          >
            {paying ? "Mark as paid" : "Reject cash-out"}
          </Button>
        </ConfirmDialog>
      ) : null}
    </Stack>
  );
}
