import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { writeSession } from "@/services/storage";
import type { Session } from "@/libs/types";
import type { ReportBody } from "@/libs/utils/reportsUtils/model";
import { ReportPage } from "./ReportPage";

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
    permissions: ["reports:read"],
    pinSetupRequired: false,
  },
};

const gstr: ReportBody = {
  id: "gstr1",
  name: "GSTR-1 (Sales)",
  description: "Outward supplies, slab-wise",
  from: "2026-11-01",
  to: "2026-11-30",
  label: "01 Nov 2026 – 30 Nov 2026",
  disclaimer: "These figures are a management worksheet, not a filed return.",
  firm: {
    name: "Care Pharmacy",
    gstin: "29ABCDE1234F1Z5",
    pan: "ABCDE1234F",
    address: "Bengaluru",
    drugLicenceNo: "KA-123",
  },
  kpis: [{ label: "Taxable", value: "200.00", money: true }],
  columns: [
    { key: "k", label: "GST slab", money: false, num: false },
    { key: "qty", label: "Qty", money: false, num: true },
    { key: "total", label: "Total", money: true, num: false },
  ],
  rows: [["18%", 2, "236.00"]],
  totals: ["TOTAL", 2, "236.00"],
  note: null,
};

const empty: ReportBody = {
  ...gstr,
  rows: [],
  totals: null,
  note: "No outward supplies in this period.",
};

const low: ReportBody = {
  id: "low-stock",
  name: "Low Stock Summary",
  description: "Items at/under reorder level",
  from: "2026-11-01",
  to: "2026-11-30",
  label: "As of today",
  columns: [{ key: "item", label: "Item", money: false, num: false }],
  rows: [],
  totals: null,
  note: "No items at or below reorder level.",
};

function renderAt(path: string, permissions: string[], body: ReportBody) {
  writeSession({ ...session, account: { ...session.account, permissions } });
  vi.stubGlobal(
    "fetch",
    vi.fn(async () => {
      return new Response(JSON.stringify(body), {
        status: 200,
        headers: { "content-type": "application/json" },
      });
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/reports/:reportId" element={<ReportPage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("ReportPage", () => {
  it("renders a GSTR-1 row and the empty note", async () => {
    renderAt("/reports/gstr1", ["reports:read", "reports:export"], gstr);
    expect((await screen.findAllByText("18%")).length).toBeGreaterThan(0);
    expect(screen.getAllByText("₹236.00").length).toBeGreaterThan(0);
    expect(screen.getByText(/GSTIN 29ABCDE1234F1Z5/)).toBeTruthy();
    expect(
      screen.getByText("These figures are a management worksheet, not a filed return."),
    ).toBeTruthy();
    expect(screen.getByText("Taxable")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Excel" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Date range" }).textContent).toContain("This month");

    cleanup();
    renderAt("/reports/gstr1", ["reports:read"], empty);
    expect(await screen.findByText("No outward supplies in this period.")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Excel" })).toBeNull();
  });

  it("hides the period on Low Stock", async () => {
    renderAt("/reports/low-stock", ["reports:read"], low);
    expect(await screen.findByText("As of today")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "This month" })).toBeNull();
    await waitFor(() =>
      expect(screen.getByText("No items at or below reorder level.")).toBeTruthy(),
    );
  });

  it("shows the empty fallback when a report has no note", async () => {
    renderAt("/reports/gstr1", ["reports:read", "reports:export"], {
      ...empty,
      note: null,
      totals: ["", "", "", ""],
    });
    expect((await screen.findAllByText("No data for this period.")).length).toBeGreaterThan(0);
  });

  it("marks negative money cells", async () => {
    renderAt("/reports/gstr1", ["reports:read"], {
      ...gstr,
      rows: [
        ["credit", 1, "-12.00"],
        ["adjust", 1, "(8.00)"],
      ],
      totals: ["TOTAL", 2, "-20.00"],
    });
    expect((await screen.findAllByText("-₹12.00")).length).toBeGreaterThan(0);
    expect(screen.getAllByText("-₹12.00")[0]?.closest("td")?.className).toContain("text-rose");
    expect(screen.getAllByText("adjust")[0]?.closest("tr")?.textContent).toContain("₹0.00");
    expect(screen.getAllByText("₹0.00")[0]?.closest("td")?.className).toContain("text-rose");
    expect(screen.getAllByText("-₹20.00")[0]?.closest("td")?.className).toContain("text-rose");
  });

  it("says an unknown report is not available", () => {
    renderAt("/reports/balance-sheet", ["reports:read"], gstr);
    expect(screen.getByText("This report is not available.")).toBeTruthy();
  });

  it("shows a sparse firm header and a count KPI", async () => {
    renderAt("/reports/gstr1", ["reports:read"], {
      ...gstr,
      firm: {
        name: "Care Pharmacy",
        gstin: null,
        pan: null,
        address: null,
        drugLicenceNo: null,
      },
      kpis: [{ label: "Documents", value: "4", money: false }],
    });
    expect(await screen.findByText("Care Pharmacy")).toBeTruthy();
    expect(screen.getByText("Documents")).toBeTruthy();
    expect(screen.getByText("4")).toBeTruthy();
  });

  it("filters rows, pages, prints, and downloads", async () => {
    const wide: ReportBody = {
      ...gstr,
      rows: [
        ["18%", 2, "236.00", "extra"],
        ...Array.from({ length: 25 }, (_, index) => [`row-${index}`, 1, "1.00"]),
      ],
      note: "Includes adjustments",
      totals: ["TOTAL", 2, "236.00", ""],
    };
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["reports:read", "reports:export"] },
    });
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:report");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    const print = vi.spyOn(window, "print").mockImplementation(() => undefined);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/export")) {
          return new Response("slab,qty\n18,2", {
            status: 200,
            headers: { "content-type": "text/csv" },
          });
        }
        return new Response(JSON.stringify(wide), {
          status: 200,
          headers: { "content-type": "application/json" },
        });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/reports/gstr1"]}>
          <Routes>
            <Route path="/reports/:reportId" element={<ReportPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect((await screen.findAllByText("18%")).length).toBeGreaterThan(0);
    expect(screen.getByText(/Includes adjustments/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Today" }));
    fireEvent.click(screen.getByRole("button", { name: "Date range" }));
    fireEvent.click(screen.getByRole("button", { name: "Custom" }));
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    fireEvent.change(screen.getByLabelText("From"), { target: { value: "2026-01-01" } });
    fireEvent.change(screen.getByLabelText("To"), { target: { value: "2026-01-31" } });
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
    fireEvent.click(screen.getByRole("button", { name: "PDF" }));
    expect(print).toHaveBeenCalled();
    fireEvent.change(screen.getByLabelText("Channel"), { target: { value: "hospital" } });
    fireEvent.change(screen.getByLabelText("Tender"), { target: { value: "cash" } });
    fireEvent.change(screen.getByLabelText("Item"), { target: { value: "med-a" } });
    fireEvent.change(screen.getByLabelText("Party"), { target: { value: "Ada" } });
    fireEvent.change(screen.getByLabelText("Search report rows"), { target: { value: "missing" } });
    expect(await screen.findByText("No rows match this search.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search report rows"), { target: { value: "18%" } });
    expect((await screen.findAllByText("18%")).length).toBeGreaterThan(0);
    fireEvent.change(screen.getByLabelText("Search report rows"), { target: { value: "" } });
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
  });

  it("shows a report load error and exports a snapshot", async () => {
    writeSession({
      ...session,
      account: { ...session.account, permissions: ["reports:read", "reports:export"] },
    });
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:report");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/export")) {
          return new Response("item\nCrocin", {
            status: 200,
            headers: { "content-type": "text/csv" },
          });
        }
        if (url.includes("low-stock")) {
          return new Response(JSON.stringify({ ...low, rows: [["Crocin"]], note: "Watch these" }), {
            status: 200,
            headers: { "content-type": "application/json" },
          });
        }
        return new Response(JSON.stringify({ detail: "Down" }), {
          status: 500,
          headers: { "content-type": "application/json" },
        });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/reports/gstr1"]}>
          <Routes>
            <Route path="/reports/:reportId" element={<ReportPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Down")).toBeTruthy();
    cleanup();
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/reports/low-stock"]}>
          <Routes>
            <Route path="/reports/:reportId" element={<ReportPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect((await screen.findAllByText("Crocin")).length).toBeGreaterThan(0);
    expect(screen.getByText(/Watch these/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Excel" }));
  });
});
