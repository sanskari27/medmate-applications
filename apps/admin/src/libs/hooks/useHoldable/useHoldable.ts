import type { PayoutHold } from "@/libs/types/payouts";
import { useCan } from "@/store/slices/auth";

export const STRICTER =
  "It is on hold already, but one person can release that hold. Yours replaces it, and only a second person can end it.";

/**
 * 12 PAY-6 and PAY-7: who can put this on hold now. A hold by an admin or compliance needs a second
 * person to end, so it can replace an open one that does not.
 */
export function useHoldable() {
  const can = useCan();
  const strict = can("pharmacy-lock:act") || can("pharmacy-lock:prepare");
  return (open: PayoutHold | null | undefined) =>
    can("payouts:act") && (!open || (strict && !open.strict));
}
