import { MaskedValue } from "@/components/molecules/MaskedValue";
import { maskText } from "@/libs/utils/maskText";
import type { RiderDetail } from "@/libs/utils/riders/model";
import { ridersService, type RiderNumber } from "@/services/riders";

/** An identity or bank number of the rider. The page holds only its end. */
export function RiderNumberValue({
  rider,
  field,
  name,
}: {
  rider: RiderDetail;
  field: Exclude<RiderNumber, "newAccountNumber" | "newUpiId">;
  /** Completes "Show …". */
  name: string;
}) {
  return (
    <MaskedValue
      name={name}
      masked={maskText(rider[field])}
      right="rider-bank:read"
      reveal={(reason) => ridersService.number(rider.accountId, field, reason)}
    />
  );
}
