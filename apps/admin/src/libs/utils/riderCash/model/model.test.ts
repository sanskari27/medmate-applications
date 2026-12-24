import { describe, expect, it } from "vitest";
import type { CashLine } from "@/libs/types/riderCash";
import { cashLine, holding } from "../../../../../test-cash";
import { afterCorrection, CASHOUT_TABS, recentHandIn, riderName, signed } from "./model";

const NOW = Date.parse("2026-12-24T05:00:00Z");

describe("recentHandIn", () => {
  const at = "2026-12-24T04:59:30Z";

  it("names the deposit of the last half hour only", () => {
    const recent = (rider: object, rows: CashLine[] = []) =>
      recentHandIn("deposit", holding(rider), rows, NOW);
    expect(recent({})).toBeNull();
    expect(recent({ lastDepositAt: "2026-12-24T04:29:00Z" })).toBeNull();
    expect(recent({ lastDepositAt: at }, [cashLine({ at, amount: "-20.50" })])).toMatch(
      /^A deposit of ₹20\.50 was recorded less than 1 min ago\./,
    );
    // On a later page of the list the entry is not there.
    expect(recent({ lastDepositAt: at })).toMatch(/^A deposit was recorded/);
  });

  it("does the same for a repayment, which is no deposit", () => {
    const paid = cashLine({ at, kind: "repaid", amount: "0.00", owed: "-300.00" });
    const rider = holding({ lastRepaymentAt: at });
    expect(recentHandIn("repayment", rider, [paid], NOW)).toMatch(
      /^A repayment of ₹300\.00 was recorded less than 1 min ago\./,
    );
    expect(recentHandIn("deposit", rider, [paid], NOW)).toBeNull();
    expect(recentHandIn("repayment", holding({ lastDepositAt: at }), [], NOW)).toBeNull();
  });
});

it("writes a change with its sign", () => {
  expect(["0.00", "150.50", "-20.00"].map(signed)).toEqual(["—", "+₹150.50", "-₹20.00"]);
});

// The same signs as RiderCashEntry.heldBack and owedBack on the server.
it.each([
  ["a deposit", { amount: "-500.00" }, "1100.00", "300.00"],
  ["a shortage", { amount: "-500.00", owed: "500.00" }, "1100.00", "200.00"],
  ["a repayment", { amount: "0.00", owed: "-500.00" }, "1000.00", "400.00"],
  ["a correction of a deposit", { amount: "500.00" }, "900.00", "300.00"],
])("knows both sums after %s is taken back in part", (_, line, held, owed) => {
  const rider = holding({ held: "1000.00", owed: "300.00" });
  expect(afterCorrection(rider, cashLine(line), "100")).toEqual({ held, owed });
});

describe("the names of rider money", () => {
  it("falls back for a rider without a name", () => {
    expect(riderName({ name: null, phone: "+91" })).toBe("+91");
    expect(riderName({ name: null })).toBe("Rider");
  });

  it("has one tab for each state", () => {
    expect(CASHOUT_TABS.map((tab) => tab.label)).toEqual([
      "Waiting",
      "Sent to the bank",
      "Paid",
      "Rejected",
      "Failed or returned",
      "All",
    ]);
  });
});
