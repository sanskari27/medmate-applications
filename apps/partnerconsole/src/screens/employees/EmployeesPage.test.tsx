import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { EmployeesPage } from "./EmployeesPage";
import { MemoryRouter } from "react-router-dom";
import { Header } from "@/components/organisms/Header/Header";
import { PageChromeProvider } from "@/components/organisms/PageChrome/PageChromeContext";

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

const list = {
  workplace: {
    name: "Sri Sai Medicals",
    tagline: "Care nearby",
    address: "12 MG Road",
    city: "Bengaluru",
    state: "Karnataka",
    phone: "+919876543210",
    logoUrl: null,
  },
  employees: [
    {
      id: "EMP-001",
      name: "Anjali Menon",
      position: "Pharmacist",
      department: "Dispensing",
      phone: "9886012345",
      email: null,
      address: null,
      dob: null,
      joinedOn: "2026-11-12",
      employment: "Full-time",
      salary: 0,
      status: "active",
      pan: null,
      aadhaar: null,
      bankName: null,
      accountName: null,
      accountNumber: null,
      ifsc: null,
      upi: null,
      emergencyName: null,
      emergencyPhone: null,
      note: null,
      bloodGroup: null,
      photo: null,
      documents: [],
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
    vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input instanceof Request ? input.url : input);
      if (url.includes("/export")) {
        return new Response("Code,Name\nEMP-001,Anjali Menon\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }
      return json(list);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <PageChromeProvider>
          <Header
            title="Employees"
            sub=""
            rail
            onMenu={() => undefined}
            onToggleRail={() => undefined}
          />
          <EmployeesPage />
        </PageChromeProvider>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("EmployeesPage", () => {
  it("opens Add Employee with the form sections and a disabled save", async () => {
    renderPage();
    expect(await screen.findByText("Anjali Menon")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Add Employee" }));
    const dialog = screen.getByRole("dialog", { name: "Add Employee" });
    const headings = [...dialog.querySelectorAll("h4")].map((heading) => heading.textContent);
    expect(headings).toEqual([
      "Personal",
      "Employment",
      "Statutory IDs",
      "Documents",
      "Salary bank account",
      "Emergency contact",
      "Notes",
    ]);
    expect(screen.getByRole("button", { name: "Add employee" })).toHaveProperty("disabled", true);
  });

  it("hides Add Employee when staff can only read", async () => {
    renderPage("staff", ["employees:read"]);
    expect(await screen.findByText("Anjali Menon")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Add Employee" })).toBeNull();
  });

  it("disables Inactive when staff can update but not delete", async () => {
    renderPage("staff", ["employees:read", "employees:update"]);
    fireEvent.click(await screen.findByText("Anjali Menon"));
    const status = within(screen.getByRole("dialog")).getByLabelText("Status") as HTMLSelectElement;
    const inactive = [...status.options].find((option) => option.value === "inactive");
    expect(inactive?.disabled).toBe(true);
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("filters, exports, and opens the id card", async () => {
    URL.createObjectURL = vi.fn(() => "blob:csv");
    URL.revokeObjectURL = vi.fn();
    renderPage();
    expect(await screen.findByText("Anjali Menon")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Position"), { target: { value: "Cashier" } });
    expect(
      screen.getByText("No employees match this filter. Add your first team member."),
    ).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Status"), { target: { value: "inactive" } });
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    fireEvent.change(screen.getByLabelText("Position"), { target: { value: "all" } });
    fireEvent.change(screen.getByLabelText("Status"), { target: { value: "all" } });
    fireEvent.change(screen.getByLabelText("Search employees"), { target: { value: "   " } });
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    fireEvent.click(screen.getByRole("button", { name: "ID card" }));
    expect(screen.getByRole("dialog", { name: /Anjali Menon/ })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("saves a new employee, a photo, and an inactivation", async () => {
    class Reader {
      result: string | null = "data:image/png;base64,qq";
      onload: null | (() => void) = null;
      readAsDataURL() {
        this.onload?.();
      }
    }
    vi.stubGlobal("FileReader", Reader);
    let reject = false;
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (method !== "GET") {
          return reject ? json({ detail: "Phone is taken" }, 400) : json(list);
        }
        return json({
          ...list,
          employees: [
            list.employees[0],
            {
              ...list.employees[0],
              id: "EMP-002",
              name: "Idle Iyer",
              status: "inactive",
              joinedOn: "",
              department: null,
              documents: [
                {
                  id: "d1",
                  label: "PAN",
                  fileName: "pan.pdf",
                  contentType: "application/pdf",
                  url: "/pan.pdf",
                },
              ],
            },
          ],
        });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <EmployeesPage />
      </Provider>,
    );
    expect(await screen.findByText("Idle Iyer")).toBeTruthy();
    expect(screen.getAllByText("Inactive").length).toBeGreaterThan(0);
    fireEvent.click(screen.getByRole("button", { name: "Add Employee" }));
    const dialog = within(screen.getByRole("dialog", { name: "Add Employee" }));
    fireEvent.change(dialog.getByLabelText("Full name *"), { target: { value: "New Hire" } });
    fireEvent.change(dialog.getByLabelText("Phone *"), { target: { value: "9886012345" } });
    reject = true;
    fireEvent.click(dialog.getByRole("button", { name: "Add employee" }));
    expect(await screen.findByText("Phone is taken")).toBeTruthy();
    reject = false;
    fireEvent.click(dialog.getByRole("button", { name: "Add employee" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(screen.getByText("Anjali Menon"));
    const editor = within(screen.getByRole("dialog"));
    fireEvent.change(document.getElementById("employee-photo-input") as HTMLInputElement, {
      target: { files: [new File(["a"], "a.png", { type: "image/png" })] },
    });
    fireEvent.change(document.getElementById("employee-doc-input") as HTMLInputElement, {
      target: { files: [new File(["p"], "pan.pdf", { type: "application/pdf" })] },
    });
    fireEvent.click(editor.getByRole("button", { name: "Save changes" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(screen.getByText("Anjali Menon"));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "ID card" }));
    expect(screen.getByRole("dialog", { name: /Anjali Menon/ })).toBeTruthy();
  });

  it("inactivates without update permission and skips the card when workplace is missing", async () => {
    writeSession({
      ...session,
      account: {
        ...session.account,
        pharmacyRole: "staff",
        permissions: ["employees:read", "employees:delete"],
      },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(list)),
    );
    const view = render(
      <Provider store={createAppStore()}>
        <EmployeesPage />
      </Provider>,
    );
    fireEvent.click(await screen.findByText("Anjali Menon"));
    fireEvent.change(within(screen.getByRole("dialog")).getByLabelText("Status"), {
      target: { value: "inactive" },
    });
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", { name: "Save changes" }),
    );
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    view.unmount();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ employees: list.employees })),
    );
    render(
      <Provider store={createAppStore()}>
        <EmployeesPage />
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "ID card" }));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("shows loading and a failed load", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(() => new Promise(() => undefined)),
    );
    const loading = render(
      <Provider store={createAppStore()}>
        <EmployeesPage />
      </Provider>,
    );
    expect(await screen.findByText("Loading employees")).toBeTruthy();
    loading.unmount();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Employees are down" }, 500)),
    );
    render(
      <Provider store={createAppStore()}>
        <EmployeesPage />
      </Provider>,
    );
    expect(await screen.findByText("Employees are down")).toBeTruthy();
  });
});
