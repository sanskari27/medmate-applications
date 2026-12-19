import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useParams } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { CatalogPage } from "./CatalogPage";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "admin",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: null,
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

const crocin = {
  productId: "DR100",
  productName: "Crocin",
  displayName: null,
  marketerName: "GSK",
  medicineType: "allopathy",
  productForm: "Tablet",
  mrp: 25,
  prescriptionRequired: false,
  package: "Strip",
  qtyAmount: null,
  qtyUnit: null,
};

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function Opened() {
  const { productId } = useParams();
  return <div>Opened {productId}</div>;
}

function renderPage() {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/catalog"]}>
        <Routes>
          <Route path="/catalog" element={<CatalogPage />} />
          <Route path="/catalog/drugs/:productId" element={<Opened />} />
          <Route path="/catalog/fmcg/:productId" element={<Opened />} />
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

describe("CatalogPage", () => {
  it("filters both catalogs, pages them, and opens a row", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        urls.push(url);
        if (!url.includes("/api/v1/catalog")) return json({ detail: "Not found" }, 404);
        if (url.includes("page=2")) {
          return json({
            drug: { items: [crocin], page: 2, size: 25, total: 30, missingDisplayName: 4 },
            fmcg: { items: [], page: 2, size: 25, total: 0, missingDisplayName: 0 },
          });
        }
        if (url.includes("displayName=missing")) {
          return json({
            drug: { items: [crocin], page: 1, size: 25, total: 1, missingDisplayName: 1 },
            fmcg: { items: [], page: 1, size: 25, total: 0, missingDisplayName: 0 },
          });
        }
        return json({
          drug: { items: [crocin], page: 1, size: 25, total: 30, missingDisplayName: 4 },
          fmcg: { items: [], page: 1, size: 25, total: 0, missingDisplayName: 0 },
        });
      }),
    );

    renderPage();
    expect(await screen.findByRole("link", { name: "Crocin" })).toBeTruthy();
    expect(screen.getByText("Missing display name")).toBeTruthy();
    expect(screen.getByRole("tab", { name: /Drugs/ })).toBeTruthy();
    expect(screen.getByText("30")).toBeTruthy();
    expect(screen.getByText("Showing 1-25 of 30 drugs · Page 1 of 2")).toBeTruthy();
    expect(urls.some((url) => url.includes("/api/v1/catalog") && url.includes("size=25"))).toBe(
      true,
    );
    expect(urls.some((url) => url.includes("kind=drug"))).toBe(true);

    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    await waitFor(() => {
      expect(urls.some((url) => url.includes("page=2"))).toBe(true);
    });

    expect(screen.queryByRole("dialog", { name: "Filters" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: /Missing display name/ }));
    fireEvent.change(screen.getByLabelText("Display name"), {
      target: { value: "missing" },
    });
    fireEvent.change(screen.getByLabelText("Text"), { target: { value: "crocin" } });
    await waitFor(() => {
      expect(
        urls.some(
          (url) =>
            url.includes("kind=drug") &&
            url.includes("displayName=missing") &&
            url.includes("q=crocin") &&
            url.includes("page=1"),
        ),
      ).toBe(true);
    });

    fireEvent.click(screen.getByRole("link", { name: "Crocin" }));
    expect(await screen.findByText("Opened DR100")).toBeTruthy();
  });

  it("sends the catalog text once, after typing pauses", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        urls.push(url);
        return json({
          drug: { items: [crocin], page: 1, size: 25, total: 1, missingDisplayName: 1 },
          fmcg: { items: [], page: 1, size: 25, total: 0, missingDisplayName: 0 },
        });
      }),
    );

    renderPage();
    expect(await screen.findByRole("link", { name: "Crocin" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Text"), { target: { value: "cr" } });
    fireEvent.change(screen.getByLabelText("Text"), { target: { value: "crocin" } });
    await waitFor(() => {
      expect(urls.map(queryValue).filter((value) => value != null)).toEqual(["crocin"]);
    });
    fireEvent.click(screen.getByText("GSK"));
    expect(await screen.findByText("Opened DR100")).toBeTruthy();
  });

  it("shows an unnamed drug, an FMCG row, and the default page size", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        if (url.includes("kind=fmcg")) {
          return json({
            drug: { items: [], page: 1, size: 25, total: 1, missingDisplayName: 1 },
            fmcg: {
              items: [
                {
                  productId: "FM 1",
                  productName: "Soap",
                  displayName: "Soap bar",
                  marketerName: null,
                  type: "Soap",
                  productForm: "Bar",
                  mrp: "45.00",
                  package: "Pack",
                },
              ],
              page: 1,
              size: 25,
              total: 1,
              missingDisplayName: 0,
            },
          });
        }
        return json({
          drug: {
            items: [{ ...crocin, productName: "" }],
            page: 1,
            size: 25,
            total: 1,
            missingDisplayName: 1,
          },
          fmcg: { items: [], page: 1, size: 25, total: 1, missingDisplayName: 0 },
        });
      }),
    );
    renderPage();
    expect(await screen.findByRole("link", { name: "DR100" })).toBeTruthy();
    fireEvent.click(screen.getByRole("tab", { name: /FMCG/ }));
    expect(await screen.findByRole("link", { name: "Soap" })).toBeTruthy();
    expect(screen.getByText("Soap bar")).toBeTruthy();
    expect(screen.getByText("Showing 1-1 of 1 FMCG · Page 1 of 1")).toBeTruthy();
    await new Promise((resolve) => setTimeout(resolve, 350));
  });

  it("covers pack, price, paging, and row-size branches", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo) => {
        const url = requestUrl(input);
        urls.push(url);
        if (url.includes("kind=fmcg")) {
          return json({
            drug: { items: [], total: 0 },
            fmcg: {
              items: [
                {
                  productId: "FM2",
                  productName: "Wash",
                  displayName: "Face wash",
                  marketerName: "Himalaya",
                  type: null,
                  productForm: null,
                  mrp: "n/a",
                  package: null,
                  qtyAmount: "abc",
                  qtyUnit: "ml",
                },
              ],
              total: 1,
            },
          });
        }
        if (url.includes("size=50")) {
          return json({
            drug: { items: [crocin], page: 1, size: 50, total: 1, missingDisplayName: 1 },
            fmcg: { items: [], page: 1, size: 50, total: 0, missingDisplayName: 0 },
          });
        }
        if (url.includes("page=2")) {
          return json({
            drug: {
              items: [
                {
                  ...crocin,
                  displayName: "Crocin Advance",
                  prescriptionRequired: true,
                  medicineType: null,
                  productForm: null,
                  mrp: null,
                  package: "Strip",
                  qtyAmount: 15,
                  qtyUnit: "count",
                },
              ],
              page: 2,
              size: 25,
              total: 30,
              missingDisplayName: 4,
            },
            fmcg: { items: [], page: 2, size: 25, total: 0, missingDisplayName: 0 },
          });
        }
        return json({
          drug: {
            items: [
              {
                ...crocin,
                package: null,
                qtyAmount: 10,
                qtyUnit: "count",
              },
              {
                ...crocin,
                productId: "DR101",
                productName: "Dolo",
                displayName: "Dolo 650",
                package: null,
                qtyAmount: null,
                qtyUnit: null,
                mrp: "",
              },
            ],
            page: 1,
            size: 25,
            total: 30,
            missingDisplayName: 4,
          },
          fmcg: { items: [], page: 1, size: 25, total: 0, missingDisplayName: 0 },
        });
      }),
    );

    renderPage();
    expect(await screen.findByRole("link", { name: "Crocin" })).toBeTruthy();
    expect(screen.getByText("10 count")).toBeTruthy();
    expect(screen.getByText("Missing MRP")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    expect(await screen.findByText("Crocin Advance")).toBeTruthy();
    expect(screen.getByText("Rx")).toBeTruthy();
    expect(screen.getByText("Strip · 15 count")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Previous" }));
    expect(await screen.findByRole("link", { name: "Crocin" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Rows"), { target: { value: "50" } });
    await waitFor(() => {
      expect(urls.some((url) => url.includes("size=50"))).toBe(true);
    });
    fireEvent.click(screen.getByRole("button", { name: /Missing display name/ }));
    fireEvent.click(screen.getByRole("button", { name: /Missing display name/ }));
    fireEvent.click(screen.getByRole("tab", { name: /FMCG/ }));
    expect(await screen.findByRole("link", { name: "Wash" })).toBeTruthy();
    expect(screen.getByText("n/a")).toBeTruthy();
    expect(screen.getByText("abc ml")).toBeTruthy();
  });

  it("clears the advanced filters and reports a failed catalog", async () => {
    let fail = false;
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        if (fail) return json({ detail: "Could not load the catalog" }, 500);
        return json({
          drug: { items: [crocin], page: 1, size: 25, total: 1, missingDisplayName: 1 },
          fmcg: { items: [], page: 1, size: 25, total: 0, missingDisplayName: 0 },
        });
      }),
    );
    renderPage();
    expect(await screen.findByRole("link", { name: "Crocin" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Form"), { target: { value: "Tablet" } });
    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    fail = true;
    fireEvent.click(screen.getByRole("tab", { name: /FMCG/ }));
    expect(await screen.findByRole("alert")).toBeTruthy();
  });
});

function queryValue(url: string) {
  return new URL(url, "http://localhost").searchParams.get("q");
}
