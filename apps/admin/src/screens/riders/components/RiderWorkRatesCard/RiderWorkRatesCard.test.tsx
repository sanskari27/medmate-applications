import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { ratesInvalid } from "@/libs/utils/riders/workRatesForm";
import { RiderWorkRatesCard } from "./RiderWorkRatesCard";

const rates = {
  perOrderRupees: "10.00",
  perKmRupees: null,
  dailyBonuses: [
    { orderCount: 4, bonusRupees: "8.00" },
    { orderCount: 2, bonusRupees: "5.00" },
  ],
};

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("RiderWorkRatesCard", () => {
  it("renders the rates heading", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response("{}", { status: 500 })),
    );
    render(
      <Provider store={createAppStore()}>
        <RiderWorkRatesCard />
      </Provider>,
    );
    expect(screen.getByRole("heading", { name: "Partner pay rates" })).toBeTruthy();
    expect(await screen.findByText("Rates could not be loaded")).toBeTruthy();
  });

  it("edits stages and reports a save failure", async () => {
    let puts = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const method = input instanceof Request ? input.method : "GET";
        if (method === "PUT") {
          puts += 1;
          if (puts === 1) return new Response(JSON.stringify({ detail: "nope" }), { status: 500 });
          return new Response(JSON.stringify(rates), { status: 200 });
        }
        return new Response(JSON.stringify({ ...rates, dailyBonuses: [] }), { status: 200 });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <RiderWorkRatesCard />
      </Provider>,
    );
    expect(await screen.findByText("No stages. A rider earns no daily bonus.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Per order rupees"), { target: { value: "nope" } });
    fireEvent.click(screen.getByRole("button", { name: "Save rates" }));
    expect(await screen.findByText(ratesInvalid)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Per order rupees"), { target: { value: "12" } });
    fireEvent.change(screen.getByLabelText("Per kilometre rupees"), { target: { value: "3" } });
    fireEvent.click(screen.getByRole("button", { name: "Add stage" }));
    fireEvent.change(screen.getByLabelText("Orders for stage 1"), { target: { value: "3" } });
    fireEvent.change(screen.getByLabelText("Bonus rupees for stage 1"), { target: { value: "9" } });
    fireEvent.click(screen.getByRole("button", { name: "Save rates" }));
    expect(await screen.findByText("nope")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Remove stage 1" }));
    fireEvent.click(screen.getByRole("button", { name: "Save rates" }));
    expect(await screen.findByText("Rates saved")).toBeTruthy();
  });
});
