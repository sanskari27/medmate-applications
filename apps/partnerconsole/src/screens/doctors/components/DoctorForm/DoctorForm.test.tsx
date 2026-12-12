import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Department } from "@/libs/utils/departmentsUtils/model";
import type { Doctor } from "@/libs/utils/doctorsUtils/model";
import { DoctorForm } from "./DoctorForm";

const departments: Department[] = [
  {
    id: "card",
    name: "Cardiology",
    code: "CARD",
    description: null,
    isActive: true,
    displayOrder: 1,
    parent: null,
  },
];

function doctor(overrides: Partial<Doctor> = {}): Doctor {
  return {
    id: "doc-1",
    code: "DR-ANU",
    firstName: "Anu",
    lastName: "Rao",
    displayName: "Dr Anu Rao",
    gender: "female",
    status: "active",
    registrationNumber: "KMC-1",
    registrationCouncil: "KMC",
    registrationState: "Karnataka",
    qualification: "MBBS",
    specialization: "General medicine",
    subSpecialization: "Diabetes",
    yearsExperience: 8,
    primaryMobile: "+919886011111",
    alternateMobile: "+919886022222",
    email: "anu@clinic.in",
    whatsapp: "+919886033333",
    relationshipStatus: "visiting",
    notes: "Remember",
    workplaceName: "City Hospital",
    workplaceType: "hospital",
    address: "12 Road",
    city: "Bengaluru",
    state: "Karnataka",
    pinCode: "560001",
    workplacePhone: "+918041111111",
    photo: { fileName: "a.png", contentType: "image/png", url: "https://cdn.example/a.png" },
    windows: [
      { type: "offline", days: ["monday", "tuesday"], start: "09:00", end: "13:00", fee: "0.00" },
      { type: "online", days: ["friday"], start: "14:00", end: "16:00", fee: "100" },
    ],
    documents: [
      {
        id: "file-1",
        documentType: "Medical registration certificate",
        fileName: "certificate.pdf",
        contentType: "application/pdf",
        verificationStatus: "pending",
        url: "/files/certificate.pdf",
      },
    ],
    department: { id: "card", name: "Cardiology", code: "CARD", isActive: true },
    ...overrides,
  };
}

function renderForm(
  props: Partial<{
    doctor: Doctor | null;
    saving: boolean;
    error: string | null;
  }> = {},
) {
  const onClose = vi.fn();
  const onSave = vi.fn();
  render(
    <DoctorForm
      doctor={props.doctor === undefined ? null : props.doctor}
      departments={departments}
      saving={props.saving ?? false}
      error={props.error ?? null}
      onClose={onClose}
      onSave={onSave}
    />,
  );
  return { onClose, onSave, dialog: within(screen.getByRole("dialog")) };
}

function setFileReader(result: string | ArrayBuffer | null) {
  class Reader {
    result: string | ArrayBuffer | null = result;
    onload: null | (() => void) = null;
    readAsDataURL() {
      this.onload?.();
    }
  }
  vi.stubGlobal("FileReader", Reader);
}

function fillNew(dialog: ReturnType<typeof within>) {
  fireEvent.change(dialog.getByLabelText("Doctor code *"), { target: { value: "DR-ANU" } });
  fireEvent.change(dialog.getByLabelText("First name *"), { target: { value: "Anu" } });
  fireEvent.change(dialog.getByLabelText("Last name *"), { target: { value: "Rao" } });
  fireEvent.change(dialog.getByLabelText("Display name *"), { target: { value: "Dr Anu Rao" } });
  fireEvent.change(dialog.getByLabelText("Gender *"), { target: { value: "female" } });
  fireEvent.change(dialog.getByLabelText("Department"), { target: { value: "card" } });
  fireEvent.change(dialog.getByLabelText("Department"), { target: { value: "" } });
  fireEvent.change(dialog.getByLabelText("Medical registration number *"), {
    target: { value: "KMC-1" },
  });
  fireEvent.change(dialog.getByLabelText("Registration council"), { target: { value: "KMC" } });
  fireEvent.change(dialog.getByLabelText("Registration state"), { target: { value: "Karnataka" } });
  fireEvent.change(dialog.getByLabelText("Qualification *"), { target: { value: "MBBS" } });
  fireEvent.change(dialog.getByLabelText("Specialization *"), {
    target: { value: "General medicine" },
  });
  fireEvent.change(dialog.getByLabelText("Sub-specialization"), { target: { value: "Diabetes" } });
  fireEvent.change(dialog.getByLabelText("Years of experience"), { target: { value: "8" } });
  fireEvent.change(dialog.getByLabelText("Primary mobile number *"), {
    target: { value: "+919886011111" },
  });
  fireEvent.change(dialog.getByLabelText("Alternate mobile number"), {
    target: { value: "+919886022222" },
  });
  fireEvent.change(dialog.getByLabelText("Email address"), { target: { value: "anu@clinic.in" } });
  fireEvent.change(dialog.getByLabelText("WhatsApp number"), {
    target: { value: "+919886033333" },
  });
  fireEvent.change(dialog.getByLabelText("Clinic / hospital name *"), {
    target: { value: "City Hospital" },
  });
  fireEvent.change(dialog.getByLabelText("Workplace type"), { target: { value: "hospital" } });
  fireEvent.change(dialog.getByLabelText("Address"), { target: { value: "12 Road" } });
  fireEvent.change(dialog.getByLabelText("City *"), { target: { value: "Bengaluru" } });
  fireEvent.change(dialog.getByLabelText("State *"), { target: { value: "Karnataka" } });
  fireEvent.change(dialog.getByLabelText("PIN code *"), { target: { value: "560001" } });
  fireEvent.change(dialog.getByLabelText("Contact number"), { target: { value: "+918041111111" } });
  fireEvent.change(dialog.getByLabelText("Relationship status"), { target: { value: "visiting" } });
  fireEvent.change(dialog.getByLabelText("Internal notes"), {
    target: { value: "Rounds at nine" },
  });
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("DoctorForm", () => {
  it("rejects an empty save, then stores a complete new doctor", () => {
    setFileReader("data:image/png;base64,qq");
    const { onClose, onSave, dialog } = renderForm();
    const form = dialog.getByRole("button", { name: "Save doctor" }).closest("form")!;
    fireEvent.submit(form);
    expect(onSave).not.toHaveBeenCalled();
    const photoInput = dialog.getByLabelText("Profile photo");
    const openPhoto = vi.spyOn(photoInput, "click").mockImplementation(() => undefined);
    fireEvent.click(dialog.getByRole("button", { name: "Photo" }));
    expect(openPhoto).toHaveBeenCalled();
    openPhoto.mockRestore();
    fireEvent.click(dialog.getByRole("button", { name: "Upload photo" }));
    fireEvent.change(dialog.getByLabelText("Profile photo"), { target: { files: [] } });
    fireEvent.change(dialog.getByLabelText("Profile photo"), {
      target: { files: [new File(["a"], "a.png", { type: "image/png" })] },
    });
    expect(dialog.getByRole("button", { name: "Change photo" })).toBeTruthy();
    fireEvent.click(dialog.getByRole("button", { name: "Remove" }));
    expect(dialog.getByRole("button", { name: "Upload photo" })).toBeTruthy();
    setFileReader(new ArrayBuffer(2));
    fireEvent.change(dialog.getByLabelText("Profile photo"), {
      target: { files: [new File(["b"], "b.png", { type: "image/png" })] },
    });
    fireEvent.change(dialog.getByLabelText("Status"), { target: { value: "inactive" } });
    fireEvent.change(dialog.getByLabelText("Status"), { target: { value: "active" } });
    fillNew(dialog);
    fireEvent.click(dialog.getByRole("checkbox", { name: "Monday" }));
    expect(dialog.getByText("Pick at least one day")).toBeTruthy();
    fireEvent.click(dialog.getByRole("checkbox", { name: "Tuesday" }));
    fireEvent.click(dialog.getByRole("checkbox", { name: "Monday" }));
    fireEvent.change(dialog.getByLabelText("Consultation type 1"), { target: { value: "online" } });
    fireEvent.change(dialog.getByLabelText("Start 1"), { target: { value: "10:00:00" } });
    fireEvent.change(dialog.getByLabelText("End 1"), { target: { value: "12:00" } });
    fireEvent.change(dialog.getByLabelText("Fee 1"), { target: { value: "500" } });
    fireEvent.click(dialog.getByRole("button", { name: "Add window" }));
    fireEvent.change(dialog.getByLabelText("Fee 2"), { target: { value: "10" } });
    fireEvent.click(dialog.getAllByRole("button", { name: "Remove window" })[0]);
    fireEvent.click(dialog.getByRole("button", { name: "Attach file" }));
    expect(dialog.getByText("Enter a document type before attaching a file.")).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Document type"), { target: { value: "Licence" } });
    expect(dialog.queryByText("Enter a document type before attaching a file.")).toBeNull();
    fireEvent.change(dialog.getByLabelText("Document type"), { target: { value: "" } });
    fireEvent.change(dialog.getByLabelText("Document file"), { target: { files: [] } });
    fireEvent.change(dialog.getByLabelText("Document file"), {
      target: { files: [new File(["c"], "c.pdf", { type: "application/pdf" })] },
    });
    expect(dialog.getByText("Enter a document type before attaching a file.")).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Document type"), { target: { value: "  Licence  " } });
    fireEvent.change(dialog.getByLabelText("Verification status"), {
      target: { value: "verified" },
    });
    const fileInput = dialog.getByLabelText("Document file");
    const click = vi.spyOn(fileInput, "click");
    fireEvent.click(dialog.getByRole("button", { name: "Attach file" }));
    expect(click).toHaveBeenCalled();
    fireEvent.change(fileInput, {
      target: { files: [new File(["c"], "licence.pdf", { type: "application/pdf" })] },
    });
    expect(dialog.getByText("licence.pdf")).toBeTruthy();
    expect(dialog.getAllByText("Verified").length).toBeGreaterThan(0);
    const status = dialog.getByLabelText("Verification status") as HTMLSelectElement;
    const extra = document.createElement("option");
    extra.value = "mystery";
    status.append(extra);
    fireEvent.change(status, { target: { value: "mystery" } });
    fireEvent.change(dialog.getByLabelText("Document type"), { target: { value: "Other" } });
    fireEvent.change(fileInput, {
      target: { files: [new File(["d"], "other.pdf", { type: "application/pdf" })] },
    });
    expect(dialog.getByText("mystery")).toBeTruthy();
    fireEvent.click(screen.getByRole("dialog"));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("dialog").parentElement!);
    expect(onClose).toHaveBeenCalledTimes(1);
    fireEvent.click(dialog.getByRole("button", { name: "Save doctor" }));
    expect(onSave).toHaveBeenCalledTimes(1);
    const [draft, stored, photo, removePhoto, pending] = onSave.mock.calls[0];
    expect(draft.code).toBe("DR-ANU");
    expect(stored).toEqual([]);
    expect(photo).toBeInstanceOf(File);
    expect(removePhoto).toBe(false);
    expect(pending).toHaveLength(2);
    const monday = dialog.getByRole("checkbox", { name: "Monday" });
    const fiberKey = Object.keys(monday).find((name) => name.startsWith("__reactFiber$"));
    let fiber = fiberKey
      ? (
          monday as unknown as Record<
            string,
            {
              return?: unknown;
              type?: { name?: string };
              memoizedState?: { next?: unknown; memoizedState?: unknown };
            } | null
          >
        )[fiberKey]
      : null;
    while (fiber && fiber.type?.name !== "DoctorForm") fiber = fiber.return as typeof fiber;
    let hook = fiber?.memoizedState;
    for (let step = 0; step < 3 && hook; step += 1) hook = hook.next as typeof hook;
    (hook?.memoizedState as { windows: unknown[] }).windows[0] = undefined;
    const propsKey = Object.keys(monday).find((name) => name.startsWith("__reactProps$"));
    (monday as unknown as Record<string, { onChange?: () => void }>)[propsKey!].onChange?.();
  });

  it("edits stored documents and removes a photo and a window", () => {
    const current = doctor();
    const { onSave, dialog } = renderForm({
      doctor: doctor({
        documents: [
          ...current.documents,
          { ...current.documents[0], id: "file-2", fileName: "licence.pdf" },
        ],
      }),
      error: "Name is taken",
    });
    expect(dialog.getByRole("alert").textContent).toBe("Name is taken");
    expect(dialog.getByRole("button", { name: "Save changes" })).toBeTruthy();
    expect(dialog.getByText("certificate.pdf")).toBeTruthy();
    fireEvent.change(dialog.getByLabelText("Verification status certificate.pdf"), {
      target: { value: "rejected" },
    });
    fireEvent.click(dialog.getByRole("button", { name: "Remove" }));
    fireEvent.click(dialog.getAllByRole("button", { name: "Remove window" })[0]);
    fireEvent.click(dialog.getByRole("button", { name: "Save changes" }));
    const [draft, stored, photo, removePhoto] = onSave.mock.calls[0];
    expect(draft.windows).toHaveLength(1);
    expect(stored[0].verificationStatus).toBe("rejected");
    expect(photo).toBeNull();
    expect(removePhoto).toBe(true);
  });

  it("hides the subtitle when the doctor has no workplace text and ignores a busy save", () => {
    const { onSave, onClose, dialog } = renderForm({
      doctor: doctor({
        specialization: "",
        workplaceName: "",
        photo: null,
        documents: [],
        windows: [],
        department: null,
      }),
      saving: true,
    });
    expect(dialog.queryByText(/Registration, workplace/)).toBeNull();
    expect(
      dialog.getByText("No documents yet. Attach a registration certificate or ID."),
    ).toBeTruthy();
    expect(dialog.getByRole("button", { name: "Saving…" })).toHaveProperty("disabled", true);
    fireEvent.submit(dialog.getByRole("button", { name: "Saving…" }).closest("form")!);
    expect(onSave).not.toHaveBeenCalled();
    fireEvent.click(dialog.getByRole("button", { name: "Cancel" }));
    fireEvent.click(dialog.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledTimes(2);
  });
});
