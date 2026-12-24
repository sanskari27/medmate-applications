import { MaskedValue } from "@/components/molecules/MaskedValue";
import type { BankAccount } from "@/libs/types/payouts";
import { shopName } from "@/libs/utils/payouts/model";
import { payoutsService } from "@/services/payouts";

/** Where the money of a pharmacy goes. The number is masked until somebody presses "Show". */
export function AccountNumber({
  account,
  pharmacyId,
  pharmacy,
}: {
  account: BankAccount;
  pharmacyId: string;
  pharmacy: string | null;
}) {
  return (
    <MaskedValue
      name={`${account.kind === "upi" ? "UPI id" : "account number"} of ${shopName(pharmacy)}`}
      masked={account.number}
      right="payouts:read"
      reveal={(reason) => payoutsService.number(pharmacyId, account.id, reason)}
    />
  );
}
