import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";
import type { ProfileApplication } from "@/libs/utils/profileUtils/model";
import { InvoiceCard } from "./InvoiceCard";

const profile = {
  invoicePrefix: "CARE",
  terms: "Goods once sold",
  acceptOnlineOrders: true,
  selfOrderKiosk: false,
  looseSelling: true,
  lowStockAlerts: false,
} as ProfileApplication;

describe("InvoiceCard", () => {
  it("shows the invoice details and links to where they are edited", () => {
    const view = render(<InvoiceCard profile={profile} documents={[]} />, {
      wrapper: MemoryRouter,
    });
    expect(screen.getByText("CARE")).toBeTruthy();
    expect(screen.getByText("Goods once sold")).toBeTruthy();
    expect(screen.getByText("Not added")).toBeTruthy();
    expect(screen.getByText("Online orders: On")).toBeTruthy();
    expect(screen.getByText("Kiosk: Off")).toBeTruthy();
    expect(
      screen.getByRole("link", { name: "Edit in Invoice Settings" }).getAttribute("href"),
    ).toBe("/invoice-settings");
    view.rerender(
      <InvoiceCard profile={{ ...profile, invoicePrefix: null, terms: null }} documents={[]} />,
    );
    expect(screen.getAllByText("Not set")).toHaveLength(2);
  });
});
