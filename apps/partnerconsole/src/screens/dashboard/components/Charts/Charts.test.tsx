import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { HBar, PurchaseChart, SalesChart, Spark } from ".";

const format = (value: number) => String(value);

describe("charts", () => {
  it("draws a spark, a bar, and every sales chart", () => {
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

    const slices = [
      { key: "cash", label: "Cash", color: "gold", amount: 9 },
      { key: "credit", label: "Credit", color: "green", amount: 1 },
    ];
    const buckets = [
      { label: "Mon", cash: 2, credit: 0 },
      { label: "Tue", cash: 0, credit: 4 },
    ];
    const { rerender } = render(
      <SalesChart
        slices={[{ ...slices[0], amount: 0 }]}
        buckets={[]}
        kind="donut"
        format={format}
      />,
    );
    expect(screen.getByText("No sales in this period.")).toBeTruthy();

    rerender(
      <SalesChart
        slices={[{ ...slices[0], amount: 10 }]}
        buckets={buckets}
        kind="donut"
        format={format}
      />,
    );
    expect(screen.getByRole("img", { name: "Payment modes" })).toBeTruthy();

    rerender(<SalesChart slices={slices} buckets={buckets} kind="donut" format={format} />);
    rerender(<SalesChart slices={slices} buckets={[]} kind="line" format={format} />);
    rerender(<SalesChart slices={slices} buckets={buckets} kind="line" format={format} />);
    expect(screen.getByRole("img", { name: "Sales trend" })).toBeTruthy();
    rerender(<SalesChart slices={slices} buckets={buckets} kind="group" format={format} />);
    expect(screen.getAllByText("Cash").length).toBeGreaterThan(0);
  });

  it("draws purchases only when the period has activity", () => {
    const view = render(<PurchaseChart buckets={[{ label: "Mon", sales: 0, purchases: 0 }]} />);
    expect(screen.getByText("No activity in this period.")).toBeTruthy();
    view.rerender(<PurchaseChart buckets={[{ label: "Mon", sales: -2, purchases: 0.4 }]} />);
    expect(screen.getByText("Purchases")).toBeTruthy();
  });
});
