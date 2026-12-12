import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import { WardsPage } from "./WardsPage";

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

const wards = {
  wards: [
    {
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
    },
  ],
};

const admissions = {
  admissions: [
    {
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
    },
  ],
};

function press(element: HTMLElement) {
  const key = Object.keys(element).find((name) => name.startsWith("__reactProps$"));
  const props = key ? (element as unknown as Record<string, { onClick?: () => void }>)[key] : null;
  props?.onClick?.();
}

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
      const url = typeof input === "string" ? input : input instanceof URL ? input.href : input.url;
      if (url.includes("/pharmacy/admissions")) return json(admissions);
      if (url.includes("/pharmacy/doctors")) return json({ doctors: [] });
      return json(wards);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <WardsPage />
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("WardsPage", () => {
  it("shows the pharmacy counts, bed map, and held bed", async () => {
    renderPage();
    expect(await screen.findByText("Orthopaedic Ward")).toBeTruthy();
    expect(screen.getByText("Wards")).toBeTruthy();
    expect(screen.getByText("Total beds")).toBeTruthy();
    expect(screen.getByText("Occupied")).toBeTruthy();
    expect(screen.getByText("Free")).toBeTruthy();
    expect(screen.getByText("Occupancy")).toBeTruthy();
    expect(screen.getByText("Admitted")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Bed map" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Admissions (1)" })).toBeTruthy();
    expect(screen.getByRole("button", { name: /ORT-4/ })).toBeTruthy();
    expect(screen.getByText("Held")).toBeTruthy();
    expect(screen.getAllByText("+ Free").length).toBeGreaterThan(0);
    fireEvent.click(screen.getByRole("button", { name: "Admit patient" }));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Manage wards" }));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Done" }));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("opens ward setup as a list and an editor", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Manage wards" }));
    const dialog = await screen.findByRole("dialog", { name: "Manage wards & beds" });
    const setup = within(dialog);
    expect(dialog.textContent).toContain("Edits save when you leave a field.");
    expect(setup.getByRole("button", { name: /Orthopaedic Ward/ })).toBeTruthy();
    expect((setup.getByLabelText("Ward name") as HTMLInputElement).value).toBe("Orthopaedic Ward");
    expect(setup.getByText("ORT-1")).toBeTruthy();
    expect(setup.getByText("The last bed is held and stays off the free list.")).toBeTruthy();
    fireEvent.click(setup.getByRole("button", { name: "New ward" }));
    expect((setup.getByLabelText("Ward name") as HTMLInputElement).value).toBe("");
    expect((setup.getByRole("button", { name: "Add ward" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
  });

  it("hides Manage wards and Admit when staff can only read", async () => {
    renderPage("staff", ["wards:read"]);
    expect(await screen.findByText("Orthopaedic Ward")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Manage wards" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Admit patient" })).toBeNull();
  });

  it("hides transfer and discharge without those keys", async () => {
    renderPage("staff", ["wards:read"]);
    fireEvent.click(await screen.findByRole("button", { name: /Asha/ }));
    const dialog = await screen.findByRole("dialog");
    expect(dialog.textContent).toContain("Asha Rao");
    expect(dialog.textContent).toContain("Outstanding");
    expect(screen.queryByRole("button", { name: /Transfer to/ })).toBeNull();
    expect(screen.queryByRole("button", { name: /discharge/i })).toBeNull();
  });

  it("maps every occupancy band and admits, transfers, and discharges", async () => {
    const busy = Array.from({ length: 3 }, (_, index) => ({
      ...admissions.admissions[0],
      id: `amb-${index}`,
      wardId: "amb",
      bed: `AMB-${index + 1}`,
      name: `Pat ${index}`,
    }));
    const full = {
      ...admissions.admissions[0],
      id: "full-stay",
      wardId: "full",
      bed: "FUL-1",
      name: "Full Stay",
    };
    const extraWards = {
      wards: [
        wards.wards[0],
        {
          ...wards.wards[0],
          id: "amb",
          name: "Amber Ward",
          code: "AMB",
          beds: 5,
          bedsHeld: 0,
          category: "Pediatric",
          floor: null,
          sister: null,
        },
        {
          ...wards.wards[0],
          id: "full",
          name: "Full Ward",
          code: "FUL",
          beds: 1,
          bedsHeld: 0,
          category: "ICU",
          floor: "",
          sister: "",
          underMaintenance: true,
          maintenanceNote: "Painting",
        },
        {
          ...wards.wards[0],
          id: "zero",
          name: "Zero Ward",
          code: "Z",
          beds: 0,
          bedsHeld: 0,
          category: "Maternity",
          underMaintenance: true,
          maintenanceNote: null,
        },
        {
          ...wards.wards[0],
          id: "fix",
          name: "Fix Ward",
          code: "FIX",
          beds: 2,
          bedsHeld: 0,
          category: "Private",
          underMaintenance: true,
          maintenanceNote: null,
        },
      ],
    };
    const meera = {
      ...admissions.admissions[0],
      id: "a-new",
      name: "Meera Nair",
      bed: "ORT-2",
      uhid: "UHID-2",
    };
    const people = { admissions: [...admissions.admissions, ...busy, full] };
    let fail = "";
    let admitted = false;
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (method !== "GET" && fail) return json({ detail: fail }, 400);
        if (
          url.includes("/admissions") &&
          method === "POST" &&
          !url.includes("/transfer") &&
          !url.includes("/discharge")
        ) {
          admitted = true;
          return json({ admission: meera });
        }
        if (method !== "GET") return json({});
        if (url.includes("/admissions")) {
          return json({ admissions: admitted ? [...people.admissions, meera] : people.admissions });
        }
        if (url.includes("/doctors")) {
          return json({
            doctors: [
              { id: "d1", status: "active", displayName: "Dr Active" },
              { id: "d2", status: "inactive", displayName: "Dr Inactive" },
            ],
          });
        }
        return json(extraWards);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <WardsPage />
      </Provider>,
    );
    expect(await screen.findByText("Orthopaedic Ward")).toBeTruthy();
    expect(screen.getByText("100%")).toBeTruthy();
    expect(screen.getByText("60%")).toBeTruthy();
    expect(screen.getByText(/Maintenance · Painting/)).toBeTruthy();
    expect(screen.getAllByText(/—/).length).toBeGreaterThan(0);
    fireEvent.click(screen.getByRole("button", { name: /Admissions/ }));
    fireEvent.click(screen.getByText("Asha Rao"));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Close" }));
    fireEvent.click(screen.getByRole("button", { name: "Bed map" }));
    fireEvent.click(screen.getByRole("button", { name: /ORT-4/ }));
    const held = screen.getByRole("button", { name: /ORT-4/ }) as HTMLButtonElement;
    press(held);
    const maintenance = screen.getByRole("button", { name: /FIX-1/ }) as HTMLButtonElement;
    press(maintenance);
    fireEvent.click(screen.getByRole("button", { name: /ORT-2/ }));
    const admit = within(await screen.findByRole("dialog", { name: "Admit patient" }));
    expect(admit.queryByRole("option", { name: "Dr Inactive" })).toBeNull();
    expect(admit.getByRole("option", { name: "Dr Active" })).toBeTruthy();
    fail = "Bed taken";
    fireEvent.change(admit.getByLabelText("Patient name *"), { target: { value: "Meera Nair" } });
    fireEvent.click(admit.getByRole("button", { name: /Admit to/ }));
    expect(await admit.findByText("Bed taken")).toBeTruthy();
    fail = "";
    fireEvent.click(admit.getByRole("button", { name: /Admit to/ }));
    const stay = within(await screen.findByRole("dialog", { name: /Meera Nair/ }));
    fail = "Could not move";
    fireEvent.click(stay.getByRole("button", { name: /Transfer to/ }));
    expect(await stay.findByText("Could not move")).toBeTruthy();
    fail = "";
    fireEvent.click(stay.getByRole("button", { name: /Transfer to/ }));
    fail = "Bill failed";
    fireEvent.click(stay.getByRole("button", { name: /Settle|Discharge/ }));
    expect(await stay.findByText("Bill failed")).toBeTruthy();
    fail = "";
    fireEvent.click(stay.getByRole("button", { name: /Settle|Discharge/ }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("creates and updates a ward, including the failures", async () => {
    let fail = "";
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const method = input instanceof Request ? input.method : (init?.method ?? "GET");
        if (method !== "GET" && fail) return json({ detail: fail }, 400);
        if (method !== "GET") return json({});
        if (url.includes("/admissions")) return json(admissions);
        if (url.includes("/doctors")) return json({ doctors: [] });
        return json(wards);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <WardsPage />
      </Provider>,
    );
    fireEvent.click(await screen.findByRole("button", { name: "Manage wards" }));
    const dialog = within(screen.getByRole("dialog", { name: "Manage wards & beds" }));
    const name = dialog.getByLabelText("Ward name");
    fireEvent.change(name, { target: { value: "Renamed" } });
    fail = "Name is taken";
    fireEvent.blur(name);
    expect(await screen.findByText("Name is taken")).toBeTruthy();
    fail = "";
    fireEvent.change(dialog.getByLabelText("Ward name"), { target: { value: "Renamed again" } });
    fireEvent.blur(dialog.getByLabelText("Ward name"));
    fireEvent.click(dialog.getByRole("button", { name: "New ward" }));
    fireEvent.change(dialog.getByLabelText("Ward name"), { target: { value: "ICU" } });
    fireEvent.change(dialog.getByLabelText("Code / bed prefix"), { target: { value: "ICU" } });
    fail = "Code is taken";
    fireEvent.click(dialog.getByRole("button", { name: "Add ward" }));
    expect(await screen.findByText("Code is taken")).toBeTruthy();
    fail = "";
    fireEvent.change(dialog.getByLabelText("Ward name"), { target: { value: "ICU" } });
    fireEvent.change(dialog.getByLabelText("Code / bed prefix"), { target: { value: "ICU" } });
    fireEvent.click(dialog.getByRole("button", { name: "Add ward" }));
    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
      await Promise.resolve();
      await Promise.resolve();
    });
    await waitFor(() =>
      expect((dialog.getByLabelText("Ward name") as HTMLInputElement).value).toBe(""),
    );
  });

  it("shows loading and a failed admissions load", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(() => new Promise(() => undefined)),
    );
    const loading = render(
      <Provider store={createAppStore()}>
        <WardsPage />
      </Provider>,
    );
    expect(await screen.findByText("Loading wards")).toBeTruthy();
    loading.unmount();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/admissions")) return json({ detail: "Admissions are down" }, 500);
        return json(wards);
      }),
    );
    const failedAdmissions = render(
      <Provider store={createAppStore()}>
        <WardsPage />
      </Provider>,
    );
    expect(await screen.findByText("Admissions are down")).toBeTruthy();
    failedAdmissions.unmount();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/wards")) return json({ detail: "Wards are down" }, 500);
        return json(admissions);
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <WardsPage />
      </Provider>,
    );
    expect(await screen.findByText("Wards are down")).toBeTruthy();
  });

  it("does not admit from a free bed when staff can only read", async () => {
    renderPage("staff", ["wards:read"]);
    const free = await screen.findByRole("button", { name: /ORT-2/ });
    fireEvent.click(free);
    expect(screen.queryByRole("dialog", { name: "Admit patient" })).toBeNull();
  });
});
