import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Distributor, DistributorAccess } from "@/libs/utils/distributorsUtils/model";
import { DistributorForm } from "./DistributorForm";

const open: DistributorAccess = { create: true, update: true, inactivate: true, pay: true };
const locked: DistributorAccess = { create: false, update: false, inactivate: false, pay: false };
const retire: DistributorAccess = { create: false, update: false, inactivate: true, pay: false };

function distributor(overrides: Partial<Distributor> = {}): Distributor {
  return {
    id: "DST-001",
    name: "Bengaluru Pharma",
    contactPerson: "Ramesh",
    phone: "9886012345",
    email: "order@bpharma.in",
    gstin: "29ABCDE1234F1Z5",
    drugLicenceNumber: "KA-W-2291",
    address: "12 Layout",
    city: "Bengaluru",
    state: "Karnataka",
    paymentTerms: "30 days credit",
    openingBalanceRupees: 100,
    outstandingRupees: 100,
    active: true,
    showInPurchases: true,
    transactions: [],
    ...overrides,
  };
}

function renderForm(
  row: Distributor | null,
  access: DistributorAccess = open,
  extra: { saving?: boolean; error?: string | null; hasLedger?: boolean } = {},
) {
  cleanup();
  const onClose = vi.fn();
  const onSave = vi.fn();
  render(
    <DistributorForm
      distributor={row}
      access={access}
      saving={extra.saving ?? false}
      error={extra.error ?? null}
      hasLedger={extra.hasLedger}
      onClose={onClose}
      onSave={onSave}
    />,
  );
  return { onClose, onSave, dialog: within(screen.getByRole("dialog")) };
}

afterEach(cleanup);

describe("DistributorForm", () => {
  it("shows field errors, then saves a complete distributor", () => {
    const scroll = vi.fn();
    Element.prototype.scrollIntoView = scroll;
    const { onSave, onClose, dialog } = renderForm(null, open, { error: "Duplicate GSTIN" });
    expect(dialog.getByText("Duplicate GSTIN")).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Add distributor" }));
    expect(dialog.getByText("Enter the distributor's name.")).toBeTruthy();
    expect(scroll).not.toHaveBeenCalled();
    fireEvent.click(dialog.getByRole("button", { name: "Add distributor" }));
    expect(scroll).toHaveBeenCalled();
    fireEvent.change(dialog.getByLabelText("Distributor / firm name"), {
      target: { value: "x".repeat(121) },
    });
    fireEvent.change(dialog.getByLabelText("Phone number"), { target: { value: "12ab345" } });
    fireEvent.change(dialog.getByLabelText("Email address"), { target: { value: "not-an-email" } });
    fireEvent.change(dialog.getByLabelText("GSTIN"), { target: { value: "bad" } });
    fireEvent.change(dialog.getByLabelText("Contact person"), { target: { value: "Ramesh" } });
    fireEvent.change(dialog.getByLabelText("Drug licence number"), { target: { value: "ka-w-1" } });
    fireEvent.change(dialog.getByLabelText("Address"), { target: { value: "12 Layout" } });
    fireEvent.change(dialog.getByLabelText("City"), { target: { value: "Bengaluru" } });
    fireEvent.change(dialog.getByLabelText("State"), { target: { value: "Karnataka" } });
    fireEvent.change(dialog.getByLabelText("Payment terms"), { target: { value: "Advance" } });
    fireEvent.change(dialog.getByLabelText("Outstanding payable"), { target: { value: "-1" } });
    fireEvent.click(dialog.getByRole("button", { name: "Add distributor" }));
    expect(
      dialog.getAllByText("Shorten the name to 120 characters or fewer.").length,
    ).toBeGreaterThan(0);
    fireEvent.change(dialog.getByLabelText("Distributor / firm name"), {
      target: { value: "City Wholesale" },
    });
    fireEvent.change(dialog.getByLabelText("Phone number"), { target: { value: "9886012345" } });
    fireEvent.change(dialog.getByLabelText("Email address"), { target: { value: "a@b.in" } });
    fireEvent.change(dialog.getByLabelText("GSTIN"), { target: { value: "29abcde1234f1z5" } });
    fireEvent.change(dialog.getByLabelText("Outstanding payable"), { target: { value: "0" } });
    fireEvent.click(dialog.getByLabelText("Show in purchases & reorder lists"));
    fireEvent.change(dialog.getByLabelText("Active status"), { target: { value: "inactive" } });
    fireEvent.change(dialog.getByLabelText("Active status"), { target: { value: "active" } });
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("dialog").parentElement!);
    fireEvent.click(dialog.getByRole("button", { name: "Add distributor" }));
    expect(onSave.mock.calls[0][0]).toMatchObject({
      name: "City Wholesale",
      gstin: "29ABCDE1234F1Z5",
      drugLicenceNumber: "KA-W-1",
      showInPurchases: false,
      paymentTerms: "Advance",
    });
  });

  it("locks the balance and hides save when the record cannot change", () => {
    const withLedger = renderForm(distributor(), locked, { hasLedger: true });
    expect(withLedger.dialog.getByLabelText("Outstanding payable")).toHaveProperty(
      "disabled",
      true,
    );
    expect(withLedger.dialog.queryByRole("button", { name: "Save changes" })).toBeNull();
    const withLines = renderForm(
      distributor({ transactions: undefined, openingBalanceRupees: 0 }),
      open,
    );
    expect(withLines.dialog.getByLabelText("Outstanding payable")).toHaveProperty(
      "disabled",
      false,
    );
    const traded = renderForm(
      distributor({
        transactions: [
          {
            id: "t1",
            type: "purchase",
            amountRupees: 10,
            runningBalanceRupees: 110,
            reference: "B1",
            note: null,
            mode: null,
            recordedAt: "2026-11-01T00:00:00Z",
          },
        ],
      }),
      retire,
    );
    expect(traded.dialog.getByLabelText("Outstanding payable")).toHaveProperty("disabled", true);
    expect(traded.dialog.getByLabelText("Distributor / firm name")).toHaveProperty(
      "disabled",
      false,
    );
    fireEvent.change(traded.dialog.getByLabelText("Distributor / firm name"), {
      target: { value: "North Edit" },
    });
    fireEvent.click(traded.dialog.getByRole("button", { name: "Save changes" }));
    expect(traded.onSave.mock.calls[0][0]).toMatchObject({ name: "North Edit", active: true });
    fireEvent.change(traded.dialog.getByLabelText("Active status"), {
      target: { value: "inactive" },
    });
    fireEvent.click(traded.dialog.getByRole("button", { name: "Save changes" }));
    expect(traded.onSave.mock.calls[1][0].active).toBe(false);
  });

  it("disables save while a write is in flight and omits it when create is off", () => {
    const busy = renderForm(distributor({ active: false }), open, { saving: true });
    expect(busy.dialog.getByRole("button", { name: "Save changes" })).toHaveProperty(
      "disabled",
      true,
    );
    const fresh = renderForm(null, locked);
    expect(fresh.dialog.queryByRole("button", { name: "Add distributor" })).toBeNull();
    fireEvent.click(fresh.dialog.getByRole("button", { name: "Cancel" }));
    fireEvent.click(fresh.dialog.getByRole("button", { name: "Close" }));
    expect(fresh.onClose).toHaveBeenCalledTimes(2);
  });
});
