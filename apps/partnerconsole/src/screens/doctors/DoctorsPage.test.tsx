import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import * as doctorModel from "@/libs/utils/doctorsUtils/model";
import { DoctorsPage } from "./DoctorsPage";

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
    pharmacyType: "hospital",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

const list = {
  doctors: [
    {
      id: "doc-1",
      code: "DR-ANU",
      firstName: "Anu",
      lastName: "Rao",
      displayName: "Dr Anu Rao",
      gender: "female",
      status: "active",
      registrationNumber: "KMC-1",
      registrationCouncil: null,
      registrationState: null,
      qualification: "MBBS",
      specialization: "General medicine",
      subSpecialization: null,
      yearsExperience: null,
      primaryMobile: "+919886011111",
      alternateMobile: null,
      email: null,
      whatsapp: null,
      relationshipStatus: "visiting",
      notes: null,
      workplaceName: "City Hospital",
      workplaceType: null,
      address: null,
      city: "Bengaluru",
      state: "Karnataka",
      pinCode: "560001",
      workplacePhone: null,
      photo: null,
      windows: [{ type: "offline", days: ["monday"], start: "09:00", end: "13:00", fee: "0.00" }],
      documents: [
        {
          id: "file-1",
          documentType: "Medical registration certificate",
          fileName: "certificate.pdf",
          contentType: "application/pdf",
          verificationStatus: "pending",
          url: "/pharmacy/doctors/doc-1/documents/file-1",
        },
      ],
    },
  ],
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(
  role: Session["account"]["pharmacyRole"] = "owner",
  permissions: string[] = [],
) {
  writeSession({
    ...session,
    account: { ...session.account, pharmacyRole: role, permissions },
  });
  vi.stubGlobal(
    "fetch",
    vi.fn(async () => json(list)),
  );
  return render(
    <Provider store={createAppStore()}>
      <DoctorsPage />
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("DoctorsPage", () => {
  it("opens Add doctor with the sections, a window, and document status", async () => {
    renderPage();
    expect(await screen.findByText("Dr Anu Rao")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Add doctor" }));
    const dialog = screen.getByRole("dialog", { name: "Add doctor" });
    const headings = [...dialog.querySelectorAll("h4")].map((heading) => heading.textContent);
    expect(headings).toEqual([
      "Basic",
      "Professional",
      "Contact",
      "Workplace",
      "Consultation",
      "Relationship",
      "Documents",
    ]);
    expect(within(dialog).getByLabelText("Consultation type 1")).toHaveProperty("value", "offline");
    expect(within(dialog).getByLabelText("Start 1")).toHaveProperty("value", "09:00");
    expect(within(dialog).getByLabelText("Verification status")).toHaveProperty("value", "pending");
    expect(within(dialog).queryByRole("button", { name: /remove document/i })).toBeNull();
    expect(screen.queryByLabelText("Doctor ID")).toBeNull();
    expect(screen.getByRole("button", { name: "Save doctor" })).toHaveProperty("disabled", true);
  });

  it("hides Add doctor when staff can only read", async () => {
    renderPage("staff", ["doctors:read"]);
    expect(await screen.findByText("Dr Anu Rao")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Add doctor" })).toBeNull();
  });

  it("hides editing when staff cannot update", async () => {
    renderPage("staff", ["doctors:read"]);
    expect(await screen.findByText("Dr Anu Rao")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Dr Anu Rao" })).toBeNull();
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("keeps an inactive current department in the choices", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = input instanceof Request ? input.url : String(input);
        if (url.includes("/pharmacy/departments")) {
          return json({
            departments: [
              {
                id: "card",
                name: "Cardiology",
                code: "CARD",
                description: null,
                isActive: true,
                displayOrder: 1,
                parent: null,
              },
              {
                id: "old",
                name: "Archive",
                code: "OLD",
                description: null,
                isActive: false,
                displayOrder: 2,
                parent: null,
              },
            ],
          });
        }
        return json({
          doctors: [
            {
              ...list.doctors[0],
              department: { id: "old", name: "Archive", code: "OLD", isActive: false },
            },
          ],
        });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <DoctorsPage />
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Dr Anu Rao" }));
    const department = screen.getByLabelText("Department") as HTMLSelectElement;
    expect([...department.options].map((option) => option.textContent)).toEqual([
      "No department",
      "Cardiology (CARD)",
      "Archive (OLD)",
    ]);
    expect(department.value).toBe("old");
    fireEvent.change(department, { target: { value: "" } });
    expect(department.value).toBe("");
  });

  it("filters the list and shows a doctor without a photo", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          doctors: [
            { ...list.doctors[0], photo: null, department: null },
            { ...list.doctors[0], id: "doc-2", displayName: "Dr Idle", status: "inactive" },
          ],
        }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <DoctorsPage />
      </Provider>,
    );
    expect(await screen.findByText("Dr Idle")).toBeTruthy();
    expect(screen.getAllByText("Inactive").length).toBeGreaterThan(0);
    expect(screen.getAllByText("—").length).toBeGreaterThan(0);
    fireEvent.change(screen.getByLabelText("Status"), { target: { value: "inactive" } });
    expect(screen.queryByRole("button", { name: "Dr Anu Rao" })).toBeNull();
    fireEvent.change(screen.getByLabelText("Status"), { target: { value: "all" } });
    fireEvent.change(screen.getByLabelText("Search doctors"), { target: { value: "nobody" } });
    expect(screen.getByText("No doctors match your search.")).toBeTruthy();
  });

  it("shows the empty and failed states", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ doctors: [] })),
    );
    const empty = render(
      <Provider store={createAppStore()}>
        <DoctorsPage />
      </Provider>,
    );
    expect(await screen.findByText("No doctors yet.")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Add doctor" }));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    empty.unmount();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Doctors are down" }, 500)),
    );
    render(
      <Provider store={createAppStore()}>
        <DoctorsPage />
      </Provider>,
    );
    expect(await screen.findByText("Doctors are down")).toBeTruthy();
  });

  it("creates a doctor and keeps the form open when the save is rejected", async () => {
    let reject = false;
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (url.includes("/departments")) return json({ departments: [] });
        if (method !== "GET") {
          return reject
            ? json({ detail: "Name is taken" }, 400)
            : json({ doctor: list.doctors[0] });
        }
        return json(list);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <DoctorsPage />
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Add doctor" }));
    const dialog = within(screen.getByRole("dialog", { name: "Add doctor" }));
    fireEvent.change(dialog.getByLabelText("Doctor code *"), { target: { value: "DR-ANU" } });
    fireEvent.change(dialog.getByLabelText("First name *"), { target: { value: "Anu" } });
    fireEvent.change(dialog.getByLabelText("Last name *"), { target: { value: "Rao" } });
    fireEvent.change(dialog.getByLabelText("Display name *"), { target: { value: "Dr Anu Rao" } });
    fireEvent.change(dialog.getByLabelText("Gender *"), { target: { value: "female" } });
    fireEvent.change(dialog.getByLabelText("Medical registration number *"), {
      target: { value: "KMC-1" },
    });
    fireEvent.change(dialog.getByLabelText("Qualification *"), { target: { value: "MBBS" } });
    fireEvent.change(dialog.getByLabelText("Specialization *"), {
      target: { value: "General medicine" },
    });
    fireEvent.change(dialog.getByLabelText("Primary mobile number *"), {
      target: { value: "+919886011111" },
    });
    fireEvent.change(dialog.getByLabelText("Clinic / hospital name *"), {
      target: { value: "City Hospital" },
    });
    fireEvent.change(dialog.getByLabelText("City *"), { target: { value: "Bengaluru" } });
    fireEvent.change(dialog.getByLabelText("State *"), { target: { value: "Karnataka" } });
    fireEvent.change(dialog.getByLabelText("PIN code *"), { target: { value: "560001" } });
    const gate = vi.spyOn(doctorModel, "draftIsValid").mockReturnValue(false);
    fireEvent.click(dialog.getByRole("button", { name: "Save doctor" }));
    expect(screen.getByRole("dialog", { name: "Add doctor" })).toBeTruthy();
    gate.mockRestore();
    reject = true;
    fireEvent.click(dialog.getByRole("button", { name: "Save doctor" }));
    expect((await screen.findByRole("alert")).textContent).toContain("Name is taken");
    reject = false;
    fireEvent.click(dialog.getByRole("button", { name: "Save doctor" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("updates with a photo, a removed photo, and a pending file", async () => {
    class Reader {
      result: string | null = "data:image/png;base64,qq";
      onload: null | (() => void) = null;
      readAsDataURL() {
        this.onload?.();
      }
    }
    vi.stubGlobal("FileReader", Reader);
    const pending: { held: ((response: Response) => void) | null } = { held: null };
    let photographed = false;
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (url.includes("/departments")) return json({ departments: [] });
        if (method !== "GET") {
          photographed = true;
          return new Promise<Response>((resolve) => {
            pending.held = resolve;
          });
        }
        const doctor = photographed
          ? {
              ...list.doctors[0],
              photo: { url: "/pharmacy/doctors/doc-1/photo", contentType: "image/png" },
            }
          : list.doctors[0];
        return json({ doctors: [doctor] });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <DoctorsPage />
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Dr Anu Rao" }));
    const dialog = within(screen.getByRole("dialog"));
    fireEvent.click(dialog.getByRole("button", { name: "Save changes" }));
    expect(await screen.findByRole("button", { name: "Saving…" })).toBeTruthy();
    fireEvent.submit(screen.getByRole("button", { name: "Saving…" }).closest("form")!);
    pending.held?.(json({ doctor: list.doctors[0] }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "Dr Anu Rao" }));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Remove" }));
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", { name: "Save changes" }),
    );
    pending.held?.(json({ doctor: list.doctors[0] }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "Dr Anu Rao" }));
    const editor = within(screen.getByRole("dialog"));
    fireEvent.change(editor.getByLabelText("Document type"), { target: { value: "Licence" } });
    fireEvent.change(editor.getByLabelText("Document file"), {
      target: { files: [new File(["c"], "licence.pdf", { type: "application/pdf" })] },
    });
    fireEvent.click(editor.getByRole("button", { name: "Save changes" }));
    pending.held?.(json({ doctor: list.doctors[0] }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "Dr Anu Rao" }));
    fireEvent.change(within(screen.getByRole("dialog")).getByLabelText("Profile photo"), {
      target: { files: [new File(["a"], "a.png", { type: "image/png" })] },
    });
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", { name: "Save changes" }),
    );
    pending.held?.(json({ doctor: list.doctors[0] }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });
});
