import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Admission, Ward } from "@/libs/utils/wardsUtils/model";
import { AdmissionModal } from "./AdmissionModal";

function ward(overrides: Partial<Ward> = {}): Ward {
  return {
    id: "w1",
    name: "Orthopaedic Ward",
    code: "ORT",
    floor: "3",
    category: "Surgical",
    beds: 4,
    sister: null,
    dailyRate: "1000.00",
    bedsHeld: 0,
    underMaintenance: false,
    maintenanceNote: null,
    ...overrides,
  };
}

function stay(overrides: Partial<Admission> = {}): Admission {
  return {
    id: "a1",
    name: "Asha Rao",
    uhid: "UHID-1",
    phone: "9886012345",
    age: 42,
    gender: "Female",
    wardId: "w1",
    wardName: "Orthopaedic Ward",
    bed: "ORT-1",
    doctor: "Dr. Iyer",
    diagnosis: "Fracture",
    payerType: "self",
    insurer: null,
    policyNo: null,
    admittedAt: "2026-11-14T00:00:00Z",
    status: "admitted",
    days: 2,
    dailyRate: "1000.00",
    outstanding: "1000.00",
    ...overrides,
  };
}

function renderModal(
  admission: Admission,
  extra: Partial<{
    wards: Ward[];
    canTransfer: boolean;
    canDischarge: boolean;
    error: string | null;
  }> = {},
) {
  cleanup();
  const onClose = vi.fn();
  const onTransfer = vi.fn();
  const onDischarge = vi.fn();
  const wards = extra.wards ?? [ward(), ward({ id: "w2", name: "ICU", code: "ICU", beds: 1 })];
  render(
    <AdmissionModal
      admission={admission}
      wards={wards}
      admissions={[admission]}
      now={Date.parse("2026-11-16T00:00:00Z")}
      canTransfer={extra.canTransfer ?? true}
      canDischarge={extra.canDischarge ?? true}
      error={extra.error ?? null}
      onClose={onClose}
      onTransfer={onTransfer}
      onDischarge={onDischarge}
    />,
  );
  return {
    onClose,
    onTransfer,
    onDischarge,
    dialog: within(screen.getByRole("dialog")),
  };
}

afterEach(cleanup);

describe("AdmissionModal", () => {
  it("transfers and settles a bill", () => {
    const view = renderModal(stay(), { error: "Ward is full" });
    expect(view.dialog.getByText("Ward is full")).toBeTruthy();
    expect(view.dialog.getByText("Dr. Iyer")).toBeTruthy();
    expect(view.dialog.getByText("9886012345")).toBeTruthy();
    fireEvent.change(view.dialog.getByLabelText("Transfer ward"), { target: { value: "w2" } });
    fireEvent.change(view.dialog.getByLabelText("Transfer bed"), { target: { value: "ICU-1" } });
    fireEvent.click(view.dialog.getByRole("button", { name: "Transfer to ICU-1" }));
    expect(view.onTransfer).toHaveBeenCalledWith("w2", "ICU-1");
    for (const mode of ["UPI", "Card", "Insurance / TPA", "Cash"]) {
      fireEvent.click(view.dialog.getByRole("button", { name: mode }));
    }
    fireEvent.click(view.dialog.getByRole("button", { name: /Settle/ }));
    expect(view.onDischarge).toHaveBeenCalledWith("cash");
    fireEvent.click(view.dialog.getByRole("button", { name: "Close" }));
    expect(view.onClose).toHaveBeenCalled();
  });

  it("discharges a settled stay and hides actions the role cannot take", () => {
    const free = renderModal(
      stay({
        outstanding: "0",
        doctor: null,
        diagnosis: null,
        phone: null,
        payerType: "insurance",
        insurer: null,
        policyNo: null,
      }),
    );
    expect(free.dialog.getAllByText("—").length).toBeGreaterThan(0);
    expect(free.dialog.getByText("Insurance")).toBeTruthy();
    fireEvent.click(free.dialog.getByRole("button", { name: /Discharge patient/ }));
    expect(free.onDischarge).toHaveBeenCalledWith(null);
    const quiet = renderModal(stay(), { canTransfer: false, canDischarge: false });
    expect(quiet.dialog.queryByLabelText("Transfer ward")).toBeNull();
    expect(quiet.dialog.queryByRole("button", { name: /Settle/ })).toBeNull();
  });

  it("disables transfer when the chosen ward has no free bed", () => {
    const view = renderModal(stay({ wardId: "missing" }), {
      wards: [ward({ beds: 1 })],
    });
    const button = view.dialog.getByRole("button", { name: "Transfer to bed" });
    expect(button).toHaveProperty("disabled", true);
    fireEvent.click(button);
    expect(view.onTransfer).not.toHaveBeenCalled();
    fireEvent.change(view.dialog.getByLabelText("Transfer ward"), { target: { value: "gone" } });
    renderModal(stay({ bed: "ORT-1" }), { wards: [ward({ beds: 1, bedsHeld: 0 })] });
  });
});
