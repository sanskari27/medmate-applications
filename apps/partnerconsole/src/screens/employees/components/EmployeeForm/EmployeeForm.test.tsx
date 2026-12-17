import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Employee, EmployeeAccess } from "@/libs/utils/employeesUtils/model";
import { EmployeeForm } from "./EmployeeForm";

const open: EmployeeAccess = { create: true, update: true, inactivate: true };
const locked: EmployeeAccess = { create: false, update: false, inactivate: false };
const retire: EmployeeAccess = { create: false, update: false, inactivate: true };

function person(overrides: Partial<Employee> = {}): Employee {
  return {
    id: "EMP-001",
    name: "Anjali Menon",
    position: "Pharmacist",
    department: "Dispensing",
    phone: "9886012345",
    email: "anjali@pharmacy.in",
    address: "12 Road",
    dob: "1992-04-01",
    joinedOn: "2020-01-15",
    employment: "Full-time",
    salary: 25000,
    status: "active",
    pan: "ABCDE1234F",
    aadhaar: "234412341234",
    bankName: "HDFC",
    accountName: "Anjali",
    accountNumber: "001",
    ifsc: "HDFC0001234",
    upi: "anjali@upi",
    emergencyName: "Ravi",
    emergencyPhone: "9999999999",
    note: "Morning shift",
    bloodGroup: "A+",
    photo: { fileName: "a.png", contentType: "image/png", url: "https://cdn.example/a.png" },
    documents: [
      {
        id: "doc-1",
        label: "PAN card",
        fileName: "pan.pdf",
        contentType: "application/pdf",
        url: "/files/pan.pdf",
      },
    ],
    ...overrides,
  };
}

function renderForm(
  employee: Employee | null,
  access: EmployeeAccess = open,
  extra: { saving?: boolean; error?: string | null; onIdCard?: () => void } = {},
) {
  cleanup();
  const onClose = vi.fn();
  const onSave = vi.fn();
  render(
    <EmployeeForm
      employee={employee}
      access={access}
      saving={extra.saving ?? false}
      error={extra.error ?? null}
      onClose={onClose}
      onSave={onSave}
      onIdCard={extra.onIdCard}
    />,
  );
  return { onClose, onSave, dialog: within(screen.getByRole("dialog")) };
}

function setReader(result: string | ArrayBuffer | null) {
  class Reader {
    result: string | ArrayBuffer | null = result;
    onload: null | (() => void) = null;
    readAsDataURL() {
      this.onload?.();
    }
  }
  vi.stubGlobal("FileReader", Reader);
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("EmployeeForm", () => {
  it("fills a new employee, attaches files, and saves", () => {
    setReader("data:image/png;base64,qq");
    const { onSave, onClose, dialog } = renderForm(null, open, { error: "Phone is taken" });
    expect(dialog.getByText("Phone is taken")).toBeTruthy();
    expect(dialog.queryByText(/^EMP-/)).toBeNull();
    const photo = document.getElementById("employee-photo-input") as HTMLInputElement;
    const openPhoto = vi.spyOn(photo, "click").mockImplementation(() => undefined);
    fireEvent.click(dialog.getByRole("button", { name: "Photo" }));
    expect(openPhoto).toHaveBeenCalled();
    openPhoto.mockRestore();
    fireEvent.click(dialog.getByRole("button", { name: "Upload photo" }));
    fireEvent.change(photo, { target: { files: [] } });
    fireEvent.change(photo, { target: { files: undefined } });
    fireEvent.change(photo, {
      target: { files: [new File(["a"], "a.png", { type: "image/png" })] },
    });
    expect(dialog.getByRole("button", { name: "Change photo" })).toBeTruthy();
    setReader(new ArrayBuffer(2));
    fireEvent.change(photo, {
      target: { files: [new File(["b"], "b.png", { type: "image/png" })] },
    });
    fireEvent.click(dialog.getByRole("button", { name: "Remove" }));
    fireEvent.change(dialog.getByLabelText("Full name *"), { target: { value: "Anjali Menon" } });
    fireEvent.change(dialog.getByLabelText("Phone *"), { target: { value: "9886012345" } });
    fireEvent.change(dialog.getByLabelText("Email"), { target: { value: "nope" } });
    expect(dialog.getByText("Email is invalid")).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Email"), { target: { value: "anjali@pharmacy.in" } });
    fireEvent.change(dialog.getByLabelText("Date of birth"), { target: { value: "1992-04-01" } });
    fireEvent.change(dialog.getByLabelText("Blood group"), { target: { value: "O+" } });
    fireEvent.change(dialog.getByLabelText("Address"), { target: { value: "12 Road" } });
    fireEvent.change(dialog.getByLabelText("Position *"), { target: { value: "Cashier" } });
    fireEvent.change(dialog.getByLabelText("Department"), { target: { value: "Dispensing" } });
    fireEvent.change(dialog.getByLabelText("Employment type"), { target: { value: "Contract" } });
    fireEvent.change(dialog.getByLabelText("Status"), { target: { value: "inactive" } });
    fireEvent.change(dialog.getByLabelText("Joining date"), { target: { value: "2024-01-01" } });
    fireEvent.change(dialog.getByLabelText("Monthly salary ₹"), { target: { value: "12a300" } });
    fireEvent.change(dialog.getByLabelText("PAN"), { target: { value: "BAD" } });
    expect(dialog.getByText("PAN is invalid")).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("PAN"), { target: { value: "abcde1234f" } });
    fireEvent.change(dialog.getByLabelText("Aadhaar"), { target: { value: "1234" } });
    fireEvent.change(dialog.getByLabelText("IFSC"), { target: { value: "bad" } });
    expect(dialog.getByText("Aadhaar is invalid")).toBeTruthy();
    expect(dialog.getByRole("button", { name: "Add employee" })).toHaveProperty("disabled", true);
    fireEvent.change(dialog.getByLabelText("Aadhaar"), { target: { value: "234412341234" } });
    expect(dialog.getByText("Invalid IFSC")).toBeTruthy();
    expect(dialog.getByRole("button", { name: "Add employee" })).toHaveProperty("disabled", true);
    fireEvent.change(dialog.getByLabelText("IFSC"), { target: { value: "hdfc0001234" } });
    fireEvent.change(dialog.getByLabelText("Bank name"), { target: { value: "HDFC" } });
    fireEvent.change(dialog.getByLabelText("Account holder name"), { target: { value: "Anjali" } });
    fireEvent.change(dialog.getByLabelText("Account number"), { target: { value: "001" } });
    fireEvent.change(dialog.getByLabelText("UPI ID"), { target: { value: "anjali@upi" } });
    fireEvent.change(dialog.getByLabelText("Contact name"), { target: { value: "Ravi" } });
    fireEvent.change(dialog.getByLabelText("Contact phone"), { target: { value: "12" } });
    expect(dialog.getByText("Emergency phone is invalid")).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Contact phone"), { target: { value: "9999999999" } });
    fireEvent.change(dialog.getByLabelText("Notes"), { target: { value: "Morning" } });
    fireEvent.change(dialog.getByLabelText("Document type"), { target: { value: "PAN card" } });
    const docs = document.getElementById("employee-doc-input") as HTMLInputElement;
    let chosen: FileList | null = null;
    Object.defineProperty(docs, "files", {
      configurable: true,
      get: () => chosen,
      set: (value: FileList | null) => {
        chosen = value;
      },
    });
    fireEvent.change(docs);
    fireEvent.click(dialog.getByRole("button", { name: "Upload photo / PDF" }));
    fireEvent.change(docs, { target: { files: undefined } });
    fireEvent.change(docs, {
      target: {
        files: [
          new File(["p"], "pan.pdf", { type: "application/pdf" }),
          new File(["q"], "extra.pdf", { type: "application/pdf" }),
        ],
      },
    });
    expect(dialog.getByText(/PAN card · pan.pdf/)).toBeTruthy();
    expect(dialog.getByText(/Documents · 2/)).toBeTruthy();
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("dialog").parentElement!);
    fireEvent.click(dialog.getByRole("button", { name: "Add employee" }));
    expect(onSave).toHaveBeenCalledTimes(1);
    const [draft, photoFile, removePhoto, pending] = onSave.mock.calls[0];
    expect(draft.pan).toBe("ABCDE1234F");
    expect(draft.salary).toBe("12300");
    expect(draft.ifsc).toBe("HDFC0001234");
    expect(photoFile).toBeNull();
    expect(removePhoto).toBe(true);
    expect(pending).toHaveLength(2);
    vi.unstubAllGlobals();
  });

  it("keeps a read-only record closed and lets a retire permission inactivate", () => {
    const { dialog } = renderForm(person(), locked);
    expect(dialog.getByText("EMP-001")).toBeTruthy();
    expect(dialog.getByRole("link", { name: "View" }).getAttribute("href")).toBe("/files/pan.pdf");
    expect(dialog.queryByRole("button", { name: "Save changes" })).toBeNull();
    expect(dialog.getByLabelText("Full name *")).toHaveProperty("disabled", true);
    const view = renderForm(person(), retire);
    const status = view.dialog.getByLabelText("Status") as HTMLSelectElement;
    expect(view.dialog.queryByRole("button", { name: "Save changes" })).toBeNull();
    fireEvent.change(status, { target: { value: "inactive" } });
    fireEvent.click(view.dialog.getByRole("button", { name: "Save changes" }));
    expect(view.onSave.mock.calls[0][0].status).toBe("inactive");
  });

  it("opens the id card, skips a busy save, and hides save without create", () => {
    const onIdCard = vi.fn();
    const busy = renderForm(person({ documents: [], photo: null, department: null }), open, {
      saving: true,
      onIdCard,
    });
    expect(
      busy.dialog.getByText("No documents yet — upload Aadhaar, PAN, licence, etc."),
    ).toBeTruthy();
    fireEvent.click(busy.dialog.getByRole("button", { name: "ID card" }));
    expect(onIdCard).toHaveBeenCalled();
    expect(busy.dialog.getByRole("button", { name: "Save changes" })).toHaveProperty(
      "disabled",
      true,
    );
    const fresh = renderForm(null, locked);
    expect(fresh.dialog.queryByRole("button", { name: "Add employee" })).toBeNull();
    fireEvent.click(fresh.dialog.getByRole("button", { name: "Cancel" }));
    fireEvent.click(fresh.dialog.getByRole("button", { name: "Close" }));
    expect(fresh.onClose).toHaveBeenCalledTimes(2);
  });
});
