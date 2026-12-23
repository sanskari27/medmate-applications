import { useEffect, useState } from "react";
import {
  AmountInput,
  Button,
  ConfirmDialog,
  DataTable,
  Field,
  Heading,
  Stack,
  Text,
} from "@medmate/ui";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  fetchCashHeld,
  recordDeposit,
  selectCashDeposit,
  selectCashHeld,
} from "@/store/slices/riderCash";
import { ModalDialog } from "@/components/molecules/ModalDialog/ModalDialog";
import { awaitingData } from "@/libs/types/asyncState";
import type { CashHolding } from "@/libs/types/riderCash";
import { money } from "@/libs/utils/orders/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { depositProblem, sumRupees } from "@/libs/utils/rupees";

function riderName(row: CashHolding): string {
  return row.name ?? row.phone ?? "Rider";
}

export function CashHeld() {
  const dispatch = useAppDispatch();
  const held = useAppSelector(selectCashHeld);
  const busy = useAppSelector(selectCashDeposit).status === "loading";
  const [rider, setRider] = useState<CashHolding | null>(null);
  const [amount, setAmount] = useState("");
  const [key, setKey] = useState("");
  const [confirming, setConfirming] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  useEffect(() => {
    void dispatch(fetchCashHeld());
  }, [dispatch]);
  // Checked against the cash held when the form opened: a retry of a saved deposit must still go out.
  const problem = rider ? depositProblem(amount, rider.held) : null;
  const heldNow = held.data?.riders.find((row) => row.accountId === rider?.accountId)?.held;

  function open(row: CashHolding) {
    setNotice(null);
    setFailure(null);
    setAmount("");
    setKey(crypto.randomUUID());
    setRider(row);
  }

  async function record(row: CashHolding) {
    const value = sumRupees([amount]);
    setFailure(null);
    try {
      const saved = await dispatch(
        recordDeposit({ accountId: row.accountId, amount: value, key }),
      ).unwrap();
      // A repeated key returns the first deposit, whatever amount is typed now.
      const recorded = sumRupees([saved.amount]);
      const earlier = recorded === value ? "" : "Your earlier try was saved. ";
      setNotice(`${earlier}Deposit of ${money(recorded)} recorded for ${riderName(row)}.`);
      setRider(null);
    } catch (error) {
      setFailure(problemMessage(error, "Could not record this deposit"));
    }
    setConfirming(false);
  }

  return (
    <Stack className="gap-3">
      <Heading level={3} className="text-[15px]">
        Cash held
      </Heading>
      {notice ? <Text className="text-[13px] font-bold text-mid">{notice}</Text> : null}
      {held.status === "failed" ? (
        <Text className="text-[12.5px] font-bold text-rose">
          {problemMessage(held.error, "Could not load the cash riders hold")}
        </Text>
      ) : null}
      {awaitingData(held) ? <Text variant="muted">Loading cash held</Text> : null}
      {held.data ? (
        <DataTable
          rows={held.data.riders}
          rowKey={(row) => row.accountId}
          empty="No rider holds cash."
          columns={[
            { key: "rider", header: "Rider", render: riderName },
            { key: "phone", header: "Phone", render: (row) => row.phone ?? "—" },
            {
              key: "held",
              header: "Cash held",
              align: "right",
              cellClassName: "font-bold tabular-nums",
              render: (row) => money(row.held),
            },
            {
              key: "action",
              header: "",
              align: "right",
              render: (row) => (
                <Button type="button" size="sm" variant="line" onClick={() => open(row)}>
                  Record deposit
                </Button>
              ),
            },
          ]}
        />
      ) : null}
      {rider && !confirming ? (
        <ModalDialog
          title={`Deposit from ${riderName(rider)}`}
          titleId="rider-deposit-title"
          onClose={() => setRider(null)}
        >
          <Field
            label="Amount handed in"
            htmlFor="rider-deposit-amount"
            hint={`This rider holds ${money(heldNow ?? "0.00")}.`}
            error={amount && problem ? problem : undefined}
          >
            <AmountInput
              id="rider-deposit-amount"
              value={amount}
              onChange={(event) => setAmount(event.target.value)}
            />
          </Field>
          {failure ? <Text className="text-[12.5px] font-bold text-rose">{failure}</Text> : null}
          <Stack direction="row" justify="end" className="gap-2">
            <Button type="button" variant="ghost" onClick={() => setRider(null)}>
              Cancel
            </Button>
            <Button type="button" disabled={problem != null} onClick={() => setConfirming(true)}>
              Continue
            </Button>
          </Stack>
        </ModalDialog>
      ) : null}
      {rider && confirming ? (
        <ConfirmDialog
          title="Record this deposit?"
          body={`${riderName(rider)} handed in ${money(sumRupees([amount]))} in cash. This cannot be undone.`}
          tone="caution"
          busy={busy}
          onClose={() => setConfirming(false)}
        >
          <Button
            type="button"
            variant="ghost"
            disabled={busy}
            onClick={() => setConfirming(false)}
          >
            Go back
          </Button>
          <Button type="button" variant="gold" disabled={busy} onClick={() => void record(rider)}>
            Record deposit
          </Button>
        </ConfirmDialog>
      ) : null}
    </Stack>
  );
}
