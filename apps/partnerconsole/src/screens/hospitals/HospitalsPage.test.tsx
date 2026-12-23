import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, useLocation } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { HospitalsPage } from "./HospitalsPage";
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
    pharmacyRole: "staff",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: ["hospitals:read", "hospitals:create", "hospitals:update"],
    pinSetupRequired: false,
  },
};

const row = {
  id: "h1",
  name: "City Hospital",
  phone: "9886012345",
  contactName: "Neel",
  outstanding: "40.00",
  advance: "0.00",
  gstin: "29ABCDE1234F1Z5",
};

const detail = {
  hospital: row,
  transactions: [
    {
      kind: "sale",
      number: "INV-1",
      billNumber: "INV-1",
      amount: "40.00",
      mode: null,
      note: null,
      at: "2026-11-12T05:00:00Z",
    },
    {
      kind: "return",
      number: "RET-1",
      billNumber: "INV-1",
      amount: "10.00",
      mode: null,
      note: "short",
      at: "2026-11-12T06:00:00Z",
    },
    {
      kind: "repayment",
      number: "HR-001",
      billNumber: null,
      amount: "30.00",
      mode: "cash",
      note: null,
      at: "2026-11-12T07:00:00Z",
    },
  ],
};

let mode: "ok" | "hang" | "error" | "empty" | "advance" | "blank" | "many" = "ok";
let saveFails = false;
const saved: Array<{ gstin?: string }> = [];
const paymentKeys: Array<string | null> = [];
let repayFails = false;

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage(permissions: string[] | null) {
  if (permissions) {
    writeSession({ ...session, account: { ...session.account, permissions } });
  } else {
    sessionStorage.clear();
  }
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input instanceof Request ? input.url : input);
      const method = input instanceof Request ? input.method : (init?.method ?? "GET");
      if (mode === "hang") return new Promise(() => undefined);
      if (mode === "error") return json({ detail: "Hospitals down" }, 500);
      if (url.includes("/export")) {
        return new Response("name\nCity Hospital\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }
      if (init?.body && !url.includes("/repayments")) saved.push(JSON.parse(String(init.body)));
      if (url.includes("/repayments") && method === "POST") {
        paymentKeys.push(new Headers(init?.headers).get("Idempotency-Key"));
        if (repayFails) return json({ detail: "Too much" }, 400);
        return json({ repayment: { code: "HR-001", outstanding: "0.00" } }, 201);
      }
      if (url.endsWith("/pharmacy/hospitals") && (method === "POST" || method === "PATCH")) {
        if (saveFails) return json({ detail: "Name is required" }, 400);
        return json({ hospital: row }, 201);
      }
      if (url.includes("/pharmacy/hospitals/h1") && method === "PATCH") {
        return json({ hospital: { ...row, name: "City Care" } });
      }
      if (url.includes("/pharmacy/hospitals/h1")) {
        if (mode === "blank") {
          return json({ hospital: { ...row, gstin: null }, transactions: [] });
        }
        if (mode === "many") {
          return json({
            hospital: row,
            transactions: Array.from({ length: 11 }, (_, index) => ({
              kind: "sale",
              number: `INV-${index + 1}`,
              billNumber: `INV-${index + 1}`,
              amount: "1.00",
              mode: null,
              note: null,
              at: "2026-11-12T05:00:00Z",
            })),
          });
        }
        return json(
          mode === "advance"
            ? { ...detail, hospital: { ...row, outstanding: "0.00", advance: "10.00" } }
            : detail,
        );
      }
      if (mode === "empty" || url.includes("q=nobody")) return json({ hospitals: [] });
      if (mode === "advance") {
        return json({ hospitals: [{ ...row, outstanding: "0.00", advance: "10.00" }] });
      }
      return json({ hospitals: [row] });
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <PageChromeProvider>
          <Header
            title="Export"
            sub=""
            rail
            onMenu={() => undefined}
            onToggleRail={() => undefined}
          />
          <HospitalsPage />
        </PageChromeProvider>
        <Where />
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
  mode = "ok";
  saveFails = false;
  repayFails = false;
  saved.length = 0;
  paymentKeys.length = 0;
});

describe("HospitalsPage", () => {
  it("shows a loading and an error state", async () => {
    mode = "hang";
    renderPage(["hospitals:read"]);
    expect(screen.getByText("Loading hospitals")).toBeTruthy();
    cleanup();
    mode = "error";
    renderPage(["hospitals:read"]);
    expect(await screen.findByRole("alert")).toHaveProperty("textContent", "Hospitals down");
  });

  it("adds a hospital, settles the ledger, and edits the account", async () => {
    renderPage(["hospitals:read", "hospitals:create", "hospitals:update"]);
    expect(await screen.findByRole("button", { name: "Credit for City Hospital" })).toBeTruthy();
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:hospitals");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    fireEvent.change(screen.getByLabelText("Search hospitals"), { target: { value: "nobody" } });
    expect(await screen.findByText("No hospitals match your search.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search hospitals"), { target: { value: "" } });
    expect(await screen.findByRole("button", { name: "Credit for City Hospital" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "History for City Hospital" }));
    expect(screen.getByRole("status").textContent).toBe("/hospital-sales?q=9886012345");
    fireEvent.click(screen.getByRole("button", { name: "Bill for City Hospital" }));
    expect(screen.getByRole("status").textContent).toBe("/hospital-billing?hospital=h1");
    fireEvent.click(screen.getByRole("button", { name: "Edit City Hospital" }));
    expect(screen.getByRole("dialog", { name: "Edit hospital" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));

    fireEvent.click(screen.getByRole("button", { name: "Add hospital" }));
    const dialog = screen.getByRole("dialog", { name: "Add hospital" });
    fireEvent.click(dialog);
    expect(screen.getByRole("dialog", { name: "Add hospital" })).toBeTruthy();
    expect((screen.getByRole("button", { name: "Save" }) as HTMLButtonElement).disabled).toBe(true);
    expect(screen.getByText("Enter the hospital's name.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "City Hospital" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "98ab86012345999" } });
    fireEvent.change(screen.getByLabelText("Person of contact"), { target: { value: "Neel" } });
    expect((screen.getByLabelText("Phone") as HTMLInputElement).value).toBe("9886012345");
    saveFails = true;
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(await screen.findByRole("alert")).toHaveProperty("textContent", "Name is required");
    saveFails = false;
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    expect(screen.queryByRole("dialog")).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Add hospital" }));
    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "City Hospital" } });
    fireEvent.change(screen.getByLabelText("Phone"), { target: { value: "9886012345" } });
    fireEvent.change(screen.getByLabelText("Person of contact"), { target: { value: "Neel" } });
    fireEvent.change(screen.getByLabelText("GSTIN"), { target: { value: "29abcde1234f1z5" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(saved.at(-1)?.gstin).toBe("29ABCDE1234F1Z5");

    fireEvent.click(screen.getByText("City Hospital"));
    expect(await screen.findByRole("dialog", { name: "Hospital ledger" })).toBeTruthy();
    expect(screen.queryByText(/Sale INV-1/)).toBeNull();
    fireEvent.click(screen.getByRole("tab", { name: "History" }));
    expect(await screen.findByText(/Sale INV-1/)).toBeTruthy();
    expect(screen.getByText(/Return RET-1 · short/)).toBeTruthy();
    expect(screen.getByText(/Payment HR-001/)).toBeTruthy();
    fireEvent.click(screen.getByRole("tab", { name: "Repayment" }));
    expect(
      (screen.getByRole("button", { name: "Record payment" }) as HTMLButtonElement).disabled,
    ).toBe(true);
    fireEvent.change(screen.getByLabelText("Amount"), { target: { value: "10.00" } });
    fireEvent.change(screen.getByLabelText("Payment mode"), { target: { value: "upi" } });
    fireEvent.change(screen.getByLabelText("Note"), { target: { value: "paid" } });
    repayFails = true;
    fireEvent.click(screen.getByRole("button", { name: "Record payment" }));
    expect(await screen.findByText("Too much")).toBeTruthy();
    repayFails = false;
    fireEvent.click(screen.getByRole("button", { name: "Record payment" }));
    await waitFor(() =>
      expect((screen.getByLabelText("Amount") as HTMLInputElement).value).toBe(""),
    );
    expect((screen.getByLabelText("Note") as HTMLInputElement).value).toBe("");
    expect(paymentKeys[1]).toBe(paymentKeys[0]);
    fireEvent.change(screen.getByLabelText("Amount"), { target: { value: "5.00" } });
    fireEvent.click(screen.getByRole("button", { name: "Record payment" }));
    await waitFor(() => expect(paymentKeys).toHaveLength(3));
    expect(paymentKeys[2]).not.toBe(paymentKeys[1]);

    fireEvent.click(screen.getByRole("button", { name: "Edit" }));
    expect(screen.getByRole("dialog", { name: "Edit hospital" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "City Care" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(saved.at(-1)?.gstin).toBe("29ABCDE1234F1Z5");
  });

  it("edits a hospital that has no GSTIN yet", async () => {
    mode = "blank";
    renderPage(["hospitals:read", "hospitals:update"]);
    fireEvent.click(await screen.findByRole("button", { name: "Credit for City Hospital" }));
    fireEvent.click(await screen.findByRole("button", { name: "Edit" }));
    expect((screen.getByLabelText("GSTIN") as HTMLInputElement).value).toBe("");
  });

  it("keeps a settlement above the outstanding balance as advance", async () => {
    renderPage(["hospitals:read", "hospitals:update"]);
    fireEvent.click(await screen.findByRole("button", { name: "Credit for City Hospital" }));
    expect(await screen.findByRole("dialog", { name: "Hospital ledger" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Amount"), { target: { value: "40.01" } });
    expect(screen.getByText("₹0.01 will be kept as advance")).toBeTruthy();
    expect(
      (screen.getByRole("button", { name: "Record payment" }) as HTMLButtonElement).disabled,
    ).toBe(false);
    fireEvent.click(screen.getByRole("button", { name: "Record payment" }));
    await waitFor(() =>
      expect((screen.getByLabelText("Amount") as HTMLInputElement).value).toBe(""),
    );
  });

  it("shows advance on the list and the ledger", async () => {
    mode = "advance";
    renderPage(["hospitals:read", "hospitals:update"]);
    expect(await screen.findByText("Advance ₹10.00")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Credit for City Hospital" }));
    expect(await screen.findByText("Outstanding ₹0.00")).toBeTruthy();
    expect(screen.getAllByText("Advance ₹10.00").length).toBeGreaterThan(1);
  });

  it("hides create and settle when the staff member cannot change hospitals", async () => {
    mode = "empty";
    renderPage(["hospitals:read"]);
    expect(await screen.findByText("No hospitals yet.")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Add hospital" })).toBeNull();
    cleanup();
    mode = "ok";
    renderPage(["hospitals:read"]);
    fireEvent.click(await screen.findByRole("button", { name: "Credit for City Hospital" }));
    expect(screen.queryByRole("button", { name: "Edit City Hospital" })).toBeNull();
    expect(await screen.findByText(/98860 12345 · Neel/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Record payment" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Edit" })).toBeNull();
    fireEvent.click(screen.getByRole("tab", { name: "History" }));
    expect(await screen.findByText(/Sale INV-1/)).toBeTruthy();
    fireEvent.click(screen.getByRole("tab", { name: "Repayment" }));
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog")).toBeNull();
    cleanup();
    renderPage(null);
    expect(await screen.findByRole("button", { name: "Credit for City Hospital" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Add hospital" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Edit City Hospital" })).toBeNull();
  });

  it("pages hospital history and shows an empty ledger", async () => {
    mode = "many";
    renderPage(["hospitals:read", "hospitals:update"]);
    fireEvent.click(await screen.findByRole("button", { name: "Credit for City Hospital" }));
    fireEvent.click(await screen.findByRole("tab", { name: "History" }));
    expect(await screen.findByText("Sale INV-1")).toBeTruthy();
    expect(screen.queryByText("Sale INV-6")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    expect(await screen.findByText("Sale INV-6")).toBeTruthy();
    expect(screen.queryByText("Sale INV-11")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    expect(await screen.findByText("Sale INV-11")).toBeTruthy();
    cleanup();
    mode = "blank";
    renderPage(["hospitals:read"]);
    fireEvent.click(await screen.findByRole("button", { name: "Credit for City Hospital" }));
    fireEvent.click(await screen.findByRole("tab", { name: "History" }));
    expect(await screen.findByText("No history yet.")).toBeTruthy();
  });

  it("shows history loading while the ledger is still loading", async () => {
    renderPage(["hospitals:read"]);
    const credit = await screen.findByRole("button", { name: "Credit for City Hospital" });
    mode = "hang";
    fireEvent.click(credit);
    fireEvent.click(screen.getByRole("tab", { name: "History" }));
    expect(screen.getByText("Loading history")).toBeTruthy();
  });
});

function Where() {
  const location = useLocation();
  return <output role="status">{location.pathname + location.search}</output>;
}
