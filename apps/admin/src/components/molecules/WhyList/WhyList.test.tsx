import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { totalWhy } from "../../../../test-page";
import { WhyList } from "./WhyList";

afterEach(cleanup);
const at = "2026-12-24T04:00:00Z";
const items = () => screen.queryAllByRole("listitem").map((item) => item.textContent);

// 03 AC-2
it("lists every payment that counts, with who did it, and the sum", () => {
  const { container } = render(<WhyList why={totalWhy} amount="1000.00" at={at} />);
  expect(items()).toEqual([
    expect.stringMatching(/^₹3,000\.00 Paid by Nia, .*24 Dec 2026/),
    expect.stringMatching(/^₹500\.00 Waits for approval, asked by a member of staff, .+2026/),
  ]);
  expect(container.textContent).toContain(
    "One person can pay one receiver up to ₹4,000 within 12 hours.",
  );
  expect(container.textContent).toContain("Together ₹3,500.00, and with this payment ₹4,500.00.");
  // fix round 2: a payment that waited then can be paid by now.
  expect(container.textContent).toMatch(/As of .*24 Dec 2026.*\. The state of a payment can be/);
  expect(container.querySelector(`time[datetime="${at}"]`)).toBeTruthy();
});

it("leaves the sum with this payment out when there is no amount", () => {
  const { container } = render(<WhyList why={totalWhy} amount={null} at={at} />);
  expect(container.textContent).toMatch(/Together ₹3,500\.00\.As of /);
});

it("says when the amount alone is the reason, and lists nothing", () => {
  render(<WhyList why={{ ...totalWhy, reason: "amount", counted: [] }} amount="9000.00" at={at} />);
  expect(screen.getByText(/This amount is more than that\.$/)).toBeTruthy();
  expect(items()).toEqual([]);
  expect(screen.queryByText(/^As of/)).toBeNull();
});

// 03 rule 9: otherwise one person could send the same money again and again.
it("says why a transfer that failed still counts", () => {
  const failed = { ...totalWhy.counted[0]!, state: "failed" as const };
  const { container } = render(
    <WhyList why={{ ...totalWhy, counted: [failed] }} amount="1000.00" at={at} />,
  );
  expect(items()[0]).toMatch(/Marked as failed, but sent to the bank by Nia/);
  expect(container.textContent).toContain(
    "A failed transfer counts for 12 hours from the time when it was sent",
  );
  cleanup();
  render(<WhyList why={totalWhy} amount="1000.00" at={at} />);
  expect(screen.queryByText(/^A failed transfer counts/)).toBeNull();
});
