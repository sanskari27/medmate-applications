import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { PatientDetail } from "@/libs/utils/patientsUtils/model";
import { CreditDialog } from "./CreditDialog";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: "pharmacy-1",
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

function patient(patch: Partial<PatientDetail> = {}): PatientDetail {
  return {
    phone: "9886012345",
    name: "Ada",
    orders: 1,
    spent: "2500.00",
    units: 1,
    lastAt: "2026-11-13T09:00:00Z",
    rx: false,
    points: 0,
    tier: "New",
    segments: [],
    creditOutstanding: "2500.00",
    daysSince: 0,
    firstAt: "2026-11-13T09:00:00Z",
    availablePoints: 0,
    given: "2500.00",
    repaid: "0.00",
    outstanding: "2500.00",
    creditLimit: "0.00",
    profile: {
      age: null,
      gender: null,
      bloodGroup: null,
      dob: null,
      address: null,
      conditions: null,
      allergies: null,
      note: null,
      consent: false,
      chronic: false,
      creditLimit: "0.00",
    },
    purchases: [],
    ledger: [
      { at: "2026-11-13T09:00:00Z", kind: "debit", label: "Bill", amount: "2500.00", ref: "INV" },
      { at: "2026-11-13T10:00:00Z", kind: "repayment", label: "Paid", amount: "10.00", ref: "R" },
    ],
    reminders: [],
    feedback: [],
    redemptions: [],
    ...patch,
  };
}

function renderDialog(value: PatientDetail, canUpdate = true) {
  writeSession(session);
  vi.stubGlobal(
    "fetch",
    vi.fn(async () => new Response(JSON.stringify({ detail: "Declined" }), { status: 400 })),
  );
  const onClose = vi.fn();
  render(
    <Provider store={createAppStore()}>
      <CreditDialog canUpdate={canUpdate} patient={value} onClose={onClose} />
    </Provider>,
  );
  return onClose;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("CreditDialog", () => {
  it("collects a preset, ignores a click inside, and closes from the backdrop", async () => {
    const onClose = renderDialog(patient());
    fireEvent.click(screen.getByRole("button", { name: "₹500.00" }));
    fireEvent.click(screen.getByRole("button", { name: "Half" }));
    fireEvent.click(screen.getByRole("button", { name: /Full/ }));
    fireEvent.change(screen.getByLabelText("Repayment amount"), { target: { value: "0" } });
    expect((screen.getByRole("button", { name: /Collect/ }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    fireEvent.change(screen.getByLabelText("Repayment amount"), { target: { value: "10" } });
    fireEvent.change(screen.getByLabelText("Payment mode"), { target: { value: "upi" } });
    fireEvent.change(screen.getByLabelText("Note"), { target: { value: "Thanks" } });
    fireEvent.click(screen.getByRole("button", { name: /Collect/ }));
    expect(await screen.findByRole("alert")).toBeTruthy();
    fireEvent.keyDown(window, { key: "Enter" });
    fireEvent.keyDown(window, { key: "Escape" });
    expect(onClose).toHaveBeenCalled();
    fireEvent.click(screen.getByRole("dialog", { name: "Credit for Ada" }));
    const calls = onClose.mock.calls.length;
    fireEvent.click(screen.getByRole("dialog", { name: "Credit for Ada" }).parentElement!);
    expect(onClose.mock.calls.length).toBeGreaterThan(calls);
    fireEvent.click(screen.getByRole("button", { name: "Dismiss" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
  });

  it("refuses a collection above the outstanding balance", () => {
    renderDialog(patient());
    fireEvent.change(screen.getByLabelText("Repayment amount"), { target: { value: "2500.01" } });
    expect(screen.getByRole("alert").textContent).toBe("Repayment is more than the balance");
    expect((screen.getByRole("button", { name: /Collect/ }) as HTMLButtonElement).disabled).toBe(
      true,
    );
    fireEvent.click(screen.getByRole("button", { name: /Collect/ }));
    expect(fetch).not.toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Repayment amount"), { target: { value: "2500.00" } });
    expect((screen.getByRole("button", { name: /Collect/ }) as HTMLButtonElement).disabled).toBe(
      false,
    );
  });

  it("hides collection when nothing is due", () => {
    renderDialog(
      patient({
        outstanding: "0",
        given: "nope",
        repaid: "",
        ledger: [],
      }),
      false,
    );
    expect(screen.getByText("No activity.")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Collect/ })).toBeNull();
    expect(screen.getAllByText("₹0.00").length).toBeGreaterThan(0);
  });
});
