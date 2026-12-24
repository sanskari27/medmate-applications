import { useAction } from "@/libs/hooks/useAction";
import { useAsked } from "@/libs/hooks/useAsked";
import type { RiderDetail } from "@/libs/utils/riders/model";
import { useAppDispatch } from "@/store";
import { decideBankChange } from "@/store/slices/riders";

type Decision = "confirm" | "refuse";

const DONE: Record<Decision, string> = {
  confirm: "The new bank details are confirmed.",
  refuse: "The new bank details are refused.",
};

const AGAIN =
  "The rider changed the bank details again. Call the rider again before you decide about them.";

/**
 * The decision about new bank details. It lives on the page, because the section goes away when
 * somebody else decides, and a newer change of the rider replaces it.
 */
export function useBankDecision(rider: RiderDetail) {
  const dispatch = useAppDispatch();
  const change = rider.bankChange;
  const action = useAction("Could not save this decision");
  const asking = useAsked<Decision>(action, () => change?.id);

  async function decide(decision: Decision, reason: string) {
    const arg = { accountId: rider.accountId, changeId: change!.id, decision, reason };
    if (await action.run(() => dispatch(decideBankChange(arg)).unwrap(), DONE[decision]))
      asking.close();
  }

  return {
    ...asking,
    decide,
    busy: action.busy,
    error: action.error,
    notice: action.notice,
    // Also instead of the refusal of the server, because this says what to do now.
    problem: asking.moved && change ? AGAIN : asking.problem,
  };
}
