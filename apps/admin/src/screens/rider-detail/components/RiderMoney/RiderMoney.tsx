import { RecordLink } from "@/components/molecules/RecordLink";
import { FactList, Section, type Fact } from "@/components/molecules/Section";
import { fieldValue, payoutLabel, type RiderDetail } from "@/libs/utils/riders/model";
import { RiderNumberValue } from "../RiderNumberValue";

export function RiderMoney({ rider, phone = false }: { rider: RiderDetail; phone?: boolean }) {
  const items: Fact[] = [
    ["Payout", payoutLabel(rider.payoutKind)],
    ["Account holder", fieldValue(rider.accountHolder)],
    [
      "Account number",
      <RiderNumberValue rider={rider} field="accountNumber" name="account number" />,
    ],
    ["IFSC", fieldValue(rider.ifsc)],
    ["UPI", <RiderNumberValue rider={rider} field="upiId" name="UPI id" />],
    ["Payout confirmed", rider.payoutAccepted ? "Yes" : "No"],
  ];
  // A role that only pays has no overview, so the phone stands with the bank details.
  if (phone) items.unshift(["Phone", fieldValue(rider.phone)]);
  return (
    <Section
      title="Payout details"
      action={
        <RecordLink to={`/rider-cash/${rider.accountId}`} right="payouts:read">
          Open cash
        </RecordLink>
      }
    >
      <FactList columns={2} items={items} />
    </Section>
  );
}
