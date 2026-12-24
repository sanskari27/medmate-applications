import { Button, Text } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { MaskedValue } from "@/components/molecules/MaskedValue";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import {
  fieldValue,
  formatWhen,
  payoutLabel,
  riderName,
  type BankChange as Change,
  type RiderDetail,
} from "@/libs/utils/riders/model";
import { ridersService } from "@/services/riders";
import { useCan } from "@/store/slices/auth";
import type { useBankDecision } from "./useBankDecision";

/** 03 APR-7: new payout details of a rider, on hold until somebody has called the rider. */
export function BankChange({
  rider,
  change,
  decision: { asked, ask, close, decide, busy, error },
}: {
  rider: RiderDetail;
  change: Change;
  decision: ReturnType<typeof useBankDecision>;
}) {
  const caller = useCan()("rider-bank:act");
  const name = riderName(rider.name);
  const bank = change.payoutKind === "bank";
  const field = bank ? "newAccountNumber" : "newUpiId";
  const label = bank ? "New account number" : "New UPI id";

  const items: Fact[] = [
    ["Call this number", change.phone],
    ["Changed", <time dateTime={change.changedAt}>{formatWhen(change.changedAt)}</time>],
    ["New payout", payoutLabel(change.payoutKind)],
    ...(bank
      ? ([
          ["New account holder", fieldValue(change.accountHolder)],
          ["New IFSC", fieldValue(change.ifsc)],
        ] satisfies Fact[])
      : []),
    [
      label,
      <>
        <MaskedValue
          name={label.toLowerCase().replace("upi", "UPI")}
          masked={bank ? change.accountNumber : change.upiId}
          right="rider-bank:read"
          reveal={(reason) => ridersService.number(rider.accountId, field, reason)}
        />
        {change.sameLook ? (
          <Text className="text-[12.5px] text-amber-ink">
            Changed. It only looks like the old one here. Press Show to compare them.
          </Text>
        ) : null}
      </>,
    ],
  ];

  return (
    <Section title={change.first ? "First bank details, on hold" : "New bank details, on hold"}>
      <Text className="mb-3 max-w-[75ch] text-[13.5px] text-ink-2">
        {change.first
          ? "MedMate pays nothing to these details before somebody has called the rider."
          : "The details below stay in use for earlier cash-outs. A cash-out that was asked for after the change waits until somebody has called the rider."}{" "}
        Use the phone number here. It is the one from before the change.
      </Text>
      <FactList columns={2} items={items} />
      {caller ? (
        <div className="mt-4 flex flex-wrap justify-between gap-2">
          <Button type="button" variant="line" onClick={() => ask("confirm")}>
            Confirm bank details
          </Button>
          <Button type="button" variant="rose" onClick={() => ask("refuse")}>
            Refuse bank details
          </Button>
        </div>
      ) : null}
      {asked ? (
        <ActionDialog
          title={
            asked === "confirm" ? "Confirm the new bank details?" : "Refuse the new bank details?"
          }
          confirm={asked === "confirm" ? "Confirm bank details" : "Refuse bank details"}
          tone={asked === "confirm" ? "plain" : "danger"}
          reason={{
            label: "Result of the call",
            hint: "For example: called at 14:30, the rider named the new bank.",
            limit: 500,
          }}
          busy={busy}
          error={error}
          onClose={close}
          onConfirm={(reason) => void decide(asked, reason)}
        >
          <p className="m-0">
            {asked === "confirm"
              ? `Continue only after ${name} said on ${change.phone} that the change is right. Cash-outs then go to the new details.`
              : change.first
                ? `The details are removed, and ${name} must add them again.`
                : `The old details are used again, and ${name} gets a message. A cash-out to the refused details must be rejected.`}
          </p>
        </ActionDialog>
      ) : null}
    </Section>
  );
}
