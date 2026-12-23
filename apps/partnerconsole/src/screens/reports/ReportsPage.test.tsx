import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import { ReportsPage } from "./ReportsPage";

function renderPage() {
  return render(
    <MemoryRouter>
      <ReportsPage />
    </MemoryRouter>,
  );
}

afterEach(() => {
  cleanup();
  sessionStorage.clear();
});

describe("ReportsPage", () => {
  it("links the payout statement and says the GST pack is not for filing", () => {
    renderPage();
    expect(screen.getByRole("link", { name: "Payout statement" }).getAttribute("href")).toBe(
      "/reports/payouts",
    );
    expect(screen.getByText(/They are not for filing/)).toBeTruthy();
  });

  it("searches names and descriptions and shows an empty column", () => {
    renderPage();
    fireEvent.change(screen.getByLabelText("Find report"), { target: { value: "daybook" } });
    expect(screen.getByRole("link", { name: /Daybook/ })).toBeTruthy();
    expect(screen.queryByRole("link", { name: /GSTR-1 \(sales\)/ })).toBeNull();
    expect(screen.queryByText("No matches")).toBeNull();
    expect(screen.queryByText("GST")).toBeNull();

    fireEvent.change(screen.getByLabelText("Find report"), { target: { value: "gst" } });
    expect(screen.getByRole("link", { name: /GSTR-1 \(sales\)/ })).toBeTruthy();
    expect(screen.getByText("GST")).toBeTruthy();
    expect(screen.queryByText("Transaction")).toBeNull();
    expect(screen.queryByText("No matches")).toBeNull();

    fireEvent.change(screen.getByLabelText("Find report"), { target: { value: "slab-wise" } });
    expect(screen.getByRole("link", { name: /GSTR-1 \(sales\)/ })).toBeTruthy();
    expect(screen.getByRole("link", { name: /GSTR-2 \(purchase\)/ })).toBeTruthy();
    expect(screen.queryByRole("link", { name: /Daybook/ })).toBeNull();

    fireEvent.change(screen.getByLabelText("Find report"), { target: { value: "zzzz" } });
    expect(screen.getAllByText("No matches")).toHaveLength(1);
    expect(screen.queryByText("Transaction")).toBeNull();
    expect(screen.queryByRole("link", { name: /Daybook/ })).toBeNull();
  });

  it("links GSTR-1 to its report and does not show a later-update note", () => {
    renderPage();
    expect(screen.getByRole("link", { name: /GSTR-1 \(sales\)/ }).getAttribute("href")).toBe(
      "/reports/gstr1",
    );
    expect(screen.getByRole("link", { name: /Sales register/ })).toBeTruthy();
    expect(screen.queryByText("This report opens in a later update.")).toBeNull();
  });

  it("toggles a filter on and off", () => {
    renderPage();
    const party = screen.getByRole("button", { name: "Party" });
    fireEvent.click(party);
    expect(party.getAttribute("aria-pressed")).toBe("true");
    fireEvent.click(party);
    expect(party.getAttribute("aria-pressed")).toBe("false");
    expect(screen.getByRole("link", { name: /Profit and loss report/ })).toBeTruthy();
    expect(screen.getByRole("link", { name: /GSTR-1 \(sales\)/ })).toBeTruthy();
    expect(screen.getByRole("link", { name: /GSTR-2 \(purchase\)/ })).toBeTruthy();
  });
});
