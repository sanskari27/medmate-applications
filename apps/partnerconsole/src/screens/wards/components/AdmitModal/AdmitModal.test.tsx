import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Admission, Ward } from "@/libs/utils/wardsUtils/model";
import { AdmitModal } from "./AdmitModal";

function ward(overrides: Partial<Ward> = {}): Ward {
  return {
    id: "w1",
    name: "Orthopaedic Ward",
    code: "ORT",
    floor: "3rd floor",
    category: "Surgical",
    beds: 4,
    sister: "Sr. Meena",
    dailyRate: "1000.00",
    bedsHeld: 1,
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
    phone: null,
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
    days: 1,
    dailyRate: "1000.00",
    outstanding: "1000.00",
    ...overrides,
  };
}

function renderModal(
  props: Partial<{
    wards: Ward[];
    admissions: Admission[];
    doctors: string[];
    preset: { wardId: string; bed: string } | null;
    error: string | null;
  }> = {},
) {
  cleanup();
  const onClose = vi.fn();
  const onSave = vi.fn();
  render(
    <AdmitModal
      wards={
        props.wards ?? [ward(), ward({ id: "w2", name: "ICU", code: "ICU", beds: 1, bedsHeld: 0 })]
      }
      admissions={props.admissions ?? [stay()]}
      doctors={props.doctors ?? ["Dr. Iyer"]}
      preset={props.preset === undefined ? null : props.preset}
      error={props.error ?? null}
      onClose={onClose}
      onSave={onSave}
    />,
  );
  return { onClose, onSave, dialog: within(screen.getByRole("dialog", { name: "Admit patient" })) };
}

afterEach(cleanup);

describe("AdmitModal", () => {
  it("admits a self-pay patient and an insured one", () => {
    const view = renderModal({ error: "Bed taken", preset: { wardId: "w1", bed: "ORT-2" } });
    expect(view.dialog.getByText("Bed taken")).toBeTruthy();
    const admit = view.dialog.getByRole("button", { name: /Admit to/ });
    fireEvent.click(admit);
    expect(view.onSave).not.toHaveBeenCalled();
    fireEvent.change(view.dialog.getByLabelText("Patient name *"), {
      target: { value: "  Meera Nair  " },
    });
    fireEvent.change(view.dialog.getByLabelText("Patient ID / UHID *"), {
      target: { value: "  UHID-9  " },
    });
    fireEvent.change(view.dialog.getByLabelText("Phone"), { target: { value: "   " } });
    fireEvent.change(view.dialog.getByLabelText("Age"), { target: { value: "" } });
    fireEvent.change(view.dialog.getByLabelText("Gender"), { target: { value: "Other" } });
    fireEvent.change(view.dialog.getByLabelText("Gender"), { target: { value: "Female" } });
    fireEvent.change(view.dialog.getByLabelText("Ward *"), { target: { value: "w2" } });
    fireEvent.change(view.dialog.getByLabelText("Bed *"), { target: { value: "ICU-1" } });
    fireEvent.change(view.dialog.getByLabelText("Attending doctor"), { target: { value: "" } });
    fireEvent.change(view.dialog.getByLabelText("Diagnosis / reason"), {
      target: { value: "   " },
    });
    fireEvent.click(view.dialog.getByRole("button", { name: "Self-pay" }));
    fireEvent.click(view.dialog.getByRole("button", { name: /Admit to ICU-1/ }));
    expect(view.onSave).toHaveBeenCalledWith({
      name: "Meera Nair",
      uhid: "UHID-9",
      phone: null,
      age: null,
      gender: "Female",
      wardId: "w2",
      bed: "ICU-1",
      doctor: null,
      diagnosis: null,
      payerType: "self",
      insurer: null,
      policyNo: null,
    });
    fireEvent.change(view.dialog.getByLabelText("Phone"), { target: { value: "9886012345" } });
    fireEvent.change(view.dialog.getByLabelText("Age"), { target: { value: "36" } });
    fireEvent.change(view.dialog.getByLabelText("Attending doctor"), {
      target: { value: "Dr. Iyer" },
    });
    fireEvent.change(view.dialog.getByLabelText("Diagnosis / reason"), {
      target: { value: "Fever" },
    });
    fireEvent.click(view.dialog.getByRole("button", { name: "Insurance / TPA" }));
    fireEvent.change(view.dialog.getByLabelText("Insurer / TPA"), {
      target: { value: "HDFC Ergo" },
    });
    fireEvent.change(view.dialog.getByLabelText("Policy / claim no."), {
      target: { value: "   " },
    });
    fireEvent.click(view.dialog.getByRole("button", { name: /Admit to ICU-1/ }));
    expect(view.onSave).toHaveBeenLastCalledWith(
      expect.objectContaining({
        phone: "9886012345",
        age: 36,
        doctor: "Dr. Iyer",
        diagnosis: "Fever",
        payerType: "insurance",
        insurer: "HDFC Ergo",
        policyNo: null,
      }),
    );
    fireEvent.change(view.dialog.getByLabelText("Policy / claim no."), {
      target: { value: "POL-1" },
    });
    fireEvent.click(view.dialog.getByRole("button", { name: /Admit to ICU-1/ }));
    expect(view.onSave.mock.calls.at(-1)?.[0].policyNo).toBe("POL-1");
    fireEvent.click(view.dialog.getByRole("button", { name: "Cancel" }));
    fireEvent.click(view.dialog.getByRole("button", { name: "Close" }));
    expect(view.onClose).toHaveBeenCalledTimes(2);
  });

  it("offers no bed when every bed is taken or the ward list is empty", () => {
    const full = renderModal({
      wards: [ward({ beds: 1, bedsHeld: 0 })],
      admissions: [stay({ bed: "ORT-1" })],
      doctors: [],
    });
    expect(full.dialog.getByRole("option", { name: "No free beds" })).toBeTruthy();
    expect(full.dialog.getByRole("button", { name: "Admit to bed" })).toHaveProperty(
      "disabled",
      true,
    );
    fireEvent.change(full.dialog.getByLabelText("Ward *"), { target: { value: "missing" } });
    const empty = renderModal({ wards: [], admissions: [], doctors: [] });
    const blocked = empty.dialog.getByRole("button", { name: "Admit to bed" }) as HTMLButtonElement;
    expect(blocked.disabled).toBe(true);
    const key = Object.keys(blocked).find((name) => name.startsWith("__reactProps$"));
    const props = key
      ? (blocked as unknown as Record<string, { onClick?: () => void }>)[key]
      : null;
    props?.onClick?.();
    expect(empty.onSave).not.toHaveBeenCalled();
  });
});
