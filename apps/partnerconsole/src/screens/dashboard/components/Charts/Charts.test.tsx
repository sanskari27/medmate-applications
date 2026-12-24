import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { HBar, PaymentSplit, RunningTotals, Spark } from ".";

afterEach(cleanup);

describe("charts", () => {
  it("draws a spark and a bar", () => {
    const view = render(<Spark data={[]} />);
    view.rerender(<Spark data={[2]} />);
    view.rerender(<Spark data={[2, 2, 5]} />);
    view.rerender(<Spark data={[Number.NaN]} />);
    view.rerender(<Spark data={[2, 5]} color="var(--color-mint)" />);
    expect(view.container.querySelector("svg")).toBeTruthy();

    render(<HBar label="Rent" right="₹10" pct={-4} color="red" />);
    render(<HBar label="Crocin" right="₹30" pct={80} color="green" rank={1} />);
    expect(screen.getByText("Rent")).toBeTruthy();
    expect(screen.getByText("Crocin")).toBeTruthy();
  });
});

describe("PaymentSplit", () => {
  const modes = [
    { key: "cash", label: "Cash", color: "green", amount: 75 },
    { key: "upi", label: "UPI", color: "blue", amount: 25 },
    { key: "card", label: "Card", color: "gold", amount: 0 },
  ];

  it("splits the collected money and keeps udhaar out of it", () => {
    render(<PaymentSplit modes={modes} udhaar={40} />);
    expect(screen.getByText("₹100.00")).toBeTruthy();
    expect(screen.getByText("75.00%")).toBeTruthy();
    expect(screen.getByText("25.00%")).toBeTruthy();
    expect(screen.queryByText("Card")).toBeNull();
    expect(screen.getByText("Udhaar given")).toBeTruthy();
    expect(screen.getByText("₹40.00")).toBeTruthy();
  });

  it("gives a refunded mode a row but no share", () => {
    render(<PaymentSplit modes={[modes[0], { ...modes[1], amount: -5 }]} udhaar={0} />);
    expect(screen.getByText("₹70.00")).toBeTruthy();
    expect(screen.getByText("-₹5.00")).toBeTruthy();
    expect(screen.getByText("100.00%")).toBeTruthy();
    expect(screen.queryByText("Udhaar given")).toBeNull();
  });

  it("shows udhaar alone, and an empty period", () => {
    const view = render(<PaymentSplit modes={[modes[2]]} udhaar={40} />);
    expect(screen.getByText("₹0.00")).toBeTruthy();
    expect(screen.getByText("₹40.00")).toBeTruthy();
    view.rerender(<PaymentSplit modes={[modes[2]]} udhaar={0} />);
    expect(screen.getByText("No collections in this period.")).toBeTruthy();
  });
});

describe("RunningTotals", () => {
  const buckets = [
    { label: "1 Dec", sales: 100, purchases: 0 },
    { label: "2 Dec", sales: 100, purchases: 500 },
    { label: "3 Dec", sales: 400, purchases: 0 },
  ];

  it("adds the days up and says which side is ahead", () => {
    const view = render(<RunningTotals buckets={buckets} />);
    expect(screen.getByText("Whole period")).toBeTruthy();
    expect(screen.getByText("Sales ahead by ₹100.00")).toBeTruthy();
    expect(screen.getByText("₹600.00")).toBeTruthy();
    view.rerender(
      <RunningTotals buckets={[...buckets, { label: "4", sales: 0, purchases: 100 }]} />,
    );
    expect(screen.getByText("Sales equal purchases")).toBeTruthy();
  });

  it("reads one day under the pointer and resets when it leaves", () => {
    render(<RunningTotals buckets={buckets} />);
    const plot = screen.getByTestId("running-totals-plot");
    vi.spyOn(plot, "getBoundingClientRect").mockReturnValue({ left: 100, width: 200 } as DOMRect);
    fireEvent(plot, new MouseEvent("pointermove", { bubbles: true, clientX: 210 }));
    expect(screen.getByText("Up to 2 Dec")).toBeTruthy();
    expect(screen.getByText("Purchases ahead by ₹300.00")).toBeTruthy();
    expect(screen.getByText("2 Dec: ₹100.00")).toBeTruthy();
    expect(screen.getByText("2 Dec: ₹500.00")).toBeTruthy();
    fireEvent(plot, new MouseEvent("pointerdown", { bubbles: true, clientX: 20 }));
    expect(screen.getByText("Up to 1 Dec")).toBeTruthy();
    fireEvent.pointerLeave(plot);
    expect(screen.getByText("Whole period")).toBeTruthy();
  });

  it("walks the days from the keyboard and survives a shorter range", () => {
    const view = render(<RunningTotals buckets={buckets} />);
    const slider = screen.getByRole("slider", { name: "Sales and purchases by date" });
    fireEvent.change(slider, { target: { value: "1" } });
    expect(slider.getAttribute("aria-valuetext")).toBe(
      "Up to 2 Dec: sales ₹200.00, purchases ₹500.00",
    );
    fireEvent.blur(slider);
    expect(screen.getByText("Whole period")).toBeTruthy();
    fireEvent.change(slider, { target: { value: "1" } });
    view.rerender(<RunningTotals buckets={buckets.slice(0, 1)} />);
    expect(screen.getByText("Whole period")).toBeTruthy();
    expect(screen.queryByRole("slider")).toBeNull();
  });

  it("labels at most five dates on a long range", () => {
    const month = Array.from({ length: 31 }, (_, index) => ({
      label: `day ${index + 1}`,
      sales: 1,
      purchases: 0,
    }));
    render(<RunningTotals buckets={month} />);
    expect(screen.getAllByText(/^day /).map((label) => label.textContent)).toEqual([
      "day 1",
      "day 9",
      "day 16",
      "day 24",
      "day 31",
    ]);
  });

  it("says so when nothing happened", () => {
    render(<RunningTotals buckets={[{ label: "Mon", sales: 0, purchases: 0 }]} />);
    expect(screen.getByText("No activity in this period.")).toBeTruthy();
  });
});
