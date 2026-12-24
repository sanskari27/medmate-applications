import type { CountedPayment, WhySecondPerson } from "@/libs/types/approvals";
import { whyText } from "@/libs/utils/approvals/model";
import { formatWhen, money } from "@/libs/utils/orders/model";
import { sumRupees } from "@/libs/utils/rupees";

const DONE: Record<CountedPayment["state"], string> = {
  waiting: "Waits for approval, asked by",
  prepared: "Prepared, not sent yet, by",
  approved: "Approved, not paid yet, by",
  sent: "Sent to the bank by",
  paid: "Paid by",
  failed: "Marked as failed, but sent to the bank by",
};

/** Why a second person is needed, with every payment that counts in the total. */
export function WhyList({
  why,
  amount,
  at,
}: {
  why: WhySecondPerson;
  amount: string | null;
  /** When the list was true. A request keeps the list of the moment when somebody asked. */
  at: string;
}) {
  return (
    <div className="grid gap-2 text-[13.5px] text-ink-2">
      <p className="m-0">{whyText(why)}</p>
      {why.counted.length > 0 ? (
        <>
          <ul className="m-0 grid list-none gap-1.5 p-0">
            {why.counted.map((row) => (
              <li key={row.state + row.at + row.amount} className="border-l-2 border-line-2 pl-2.5">
                <b className="tabular-nums text-ink">{money(row.amount)}</b> {DONE[row.state]}{" "}
                {row.by ?? "a member of staff"},{" "}
                <time dateTime={row.at} className="whitespace-nowrap">
                  {formatWhen(row.at)}
                </time>
              </li>
            ))}
          </ul>
          <p className="m-0">
            Together <b className="tabular-nums">{money(why.total)}</b>
            {amount ? (
              <>
                , and with this payment{" "}
                <b className="tabular-nums">{money(sumRupees([why.total, amount]))}</b>
              </>
            ) : null}
            .
          </p>
          {why.counted.some((row) => row.state === "failed") ? (
            <p className="m-0">
              A failed transfer counts for {why.onePerson.hours} hours from the time when it was
              sent, because the money can have left. So a second attempt on the same day may need an
              admin.
            </p>
          ) : null}
          <p className="m-0 text-[12.5px] text-muted">
            As of <time dateTime={at}>{formatWhen(at)}</time>. The state of a payment can be another
            one by now.
          </p>
        </>
      ) : null}
    </div>
  );
}
