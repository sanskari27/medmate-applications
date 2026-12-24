import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import * as catalogModel from "@/libs/utils/catalog/model";
import { fetchProduct } from "@/store/slices/catalog";
import { CatalogEditorPage } from "./CatalogEditorPage";
import { held } from "../../../test-page";

vi.mock("react-router-dom", async () => {
  const actual = await vi.importActual<typeof import("react-router-dom")>("react-router-dom");
  return {
    ...actual,
    useParams: () =>
      (globalThis as { __nullProductId?: boolean }).__nullProductId
        ? { productId: null }
        : actual.useParams(),
  };
});

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "staff",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: null,
    rejection: null,
    subtypes: ["sales"],
    permissions: [],
    pinSetupRequired: false,
  },
};

const stored = {
  productId: "DR100",
  productName: "Crocin",
  displayName: null,
  prescriptionRequired: false,
  ingredients: [{ name: "Paracetamol", strength: "500 mg" }],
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

function submitPage() {
  const form = document.querySelector("form");
  if (!(form instanceof HTMLFormElement)) throw new Error("missing form");
  fireEvent.submit(form);
}

function submitDialog() {
  const form = document.querySelector("dialog form");
  if (!(form instanceof HTMLFormElement)) throw new Error("missing dialog form");
  fireEvent.submit(form);
}

function renderAt(path: string, store = createAppStore()) {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/catalog/drugs/new" element={<CatalogEditorPage kind="drug" />} />
          <Route path="/catalog/drugs/:productId" element={<CatalogEditorPage kind="drug" />} />
          <Route path="/catalog/fmcg/new" element={<CatalogEditorPage kind="fmcg" />} />
          <Route path="/catalog/fmcg/:productId" element={<CatalogEditorPage kind="fmcg" />} />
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

describe("CatalogEditorPage", () => {
  it("creates a drug", async () => {
    const bodies: Record<string, unknown>[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : null;
        const url = requestUrl(input);
        const method = (init?.method ?? request?.method ?? "GET").toUpperCase();
        if (url.includes("/api/v1/catalog/drugs") && method === "POST") {
          const raw = init?.body ?? (request ? await request.clone().text() : "{}");
          bodies.push(JSON.parse(String(raw || "{}")) as Record<string, unknown>);
          return json(
            { drug: [{ ...stored, productId: "DR200", productName: "Zinc" }], fmcg: [] },
            201,
          );
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/catalog/drugs/new");
    expect(screen.queryByLabelText("Introduction")).toBeNull();
    expect(screen.getByLabelText("Quantity")).toBeTruthy();
    expect(screen.getByLabelText("Quantity unit")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit details" }));
    expect(await screen.findByLabelText("Introduction")).toBeTruthy();
    expect(screen.queryByLabelText("Quantity")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Done" }));
    await waitFor(() => {
      expect(screen.queryByRole("dialog")).toBeNull();
    });
    fireEvent.change(screen.getByLabelText("Product id *"), { target: { value: "DR200" } });
    fireEvent.change(screen.getByLabelText("Product name *"), { target: { value: "Zinc" } });
    fireEvent.change(screen.getByLabelText("Packaging type"), { target: { value: "Strip" } });
    fireEvent.change(screen.getByLabelText("Quantity"), { target: { value: "10" } });
    fireEvent.change(screen.getByLabelText("Quantity unit"), { target: { value: "count" } });
    fireEvent.click(screen.getByRole("switch", { name: "Sell loose" }));
    const category = screen.getByRole("textbox", { name: "Add category" });
    fireEvent.change(category, { target: { value: "Pain" } });
    fireEvent.keyDown(category, { key: "Enter" });
    fireEvent.click(screen.getByRole("button", { name: "Create product" }));
    await waitFor(() => {
      expect(bodies[0]?.productId).toBe("DR200");
    });
    expect(bodies[0]?.productName).toBe("Zinc");
    expect(bodies[0]?.categories).toEqual(["Pain"]);
    expect(bodies[0]?.prescriptionRequired).toBe(false);
    expect(bodies[0]?.packagingType).toBe("Strip");
    expect(bodies[0]?.qtyAmount).toBe(10);
    expect(bodies[0]?.qtyUnit).toBe("count");
    expect(bodies[0]?.looselySellable).toBe(true);
    expect(bodies[0]?.displayName).toBeUndefined();
    expect(await screen.findByText("Saved.")).toBeTruthy();
  });

  it("saves a display name and shows a duplicate", async () => {
    const bodies: Record<string, unknown>[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : null;
        const url = requestUrl(input);
        const method = (init?.method ?? request?.method ?? "GET").toUpperCase();
        if (url.includes("/api/v1/catalog/drugs/DR100") && method === "PUT") {
          const raw = init?.body ?? (request ? await request.clone().text() : "{}");
          const body = JSON.parse(String(raw || "{}")) as Record<string, unknown>;
          bodies.push(body);
          if (body.displayName === "Counter Crocin") {
            return json({ detail: "Product already exists" }, 409);
          }
          return json({ drug: [stored], fmcg: [] });
        }
        if (url.includes("/api/products/DR100")) {
          return json({ drug: [stored], fmcg: [] });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/catalog/drugs/DR100");
    const displayName = await screen.findByLabelText("Display name");
    expect((screen.getByLabelText("Product id *") as HTMLInputElement).readOnly).toBe(true);
    fireEvent.change(displayName, { target: { value: "Counter Crocin" } });
    fireEvent.click(screen.getByRole("button", { name: "Save product" }));
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toBe("Product already exists");
    expect(bodies[0]?.displayName).toBe("Counter Crocin");
    expect(bodies[0]?.productId).toBe("DR100");
    expect(bodies[0]?.ingredients).toEqual([{ name: "Paracetamol", strength: "500 mg" }]);
    expect(screen.getByText("Paracetamol")).toBeTruthy();
  });

  it("adds and edits a category on the shelf", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Not found" }, 404)),
    );

    renderAt("/catalog/fmcg/new");
    const add = screen.getByRole("textbox", { name: "Add category" });
    fireEvent.change(add, { target: { value: "Skin" } });
    fireEvent.keyDown(add, { key: "Enter" });
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(screen.getByText("Skin")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Edit Skin" }));
    const editing = screen.getByRole("textbox", { name: "Edit Skin" });
    fireEvent.change(editing, { target: { value: "Bath" } });
    fireEvent.keyDown(editing, { key: "Enter" });
    expect(screen.getByText("Bath")).toBeTruthy();
    expect(screen.queryByText("Skin")).toBeNull();
  });

  it("rejects an invalid drug, then fills the detail fields", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Not found" }, 404)),
    );
    renderAt("/catalog/drugs/new");
    submitPage();
    expect((await screen.findByRole("alert")).textContent).toBe("Product is not valid");
    expect(screen.queryByLabelText("Introduction")).toBeNull();

    fireEvent.change(screen.getByLabelText("Product id *"), { target: { value: "DR9" } });
    submitPage();
    expect(screen.queryByLabelText("Introduction")).toBeNull();

    fireEvent.change(screen.getByLabelText("Product name *"), { target: { value: "Zinc" } });
    fireEvent.change(screen.getByLabelText("MRP"), { target: { value: "nope" } });
    submitPage();
    const introduction = await screen.findByLabelText("Introduction");
    fireEvent.change(introduction, { target: { value: "Helps" } });
    fireEvent.click(screen.getByRole("button", { name: "Done" }));
    expect(screen.getByText(/1 of \d+ filled/)).toBeTruthy();
    expect(screen.getByText("Introduction")).toBeTruthy();
    fireEvent.click(screen.getByRole("radio", { name: "Yes" }));
    fireEvent.click(screen.getByRole("radio", { name: "No" }));
  });

  it("adds, edits, and removes text and object rows", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : null;
        const url = requestUrl(input);
        const method = (init?.method ?? request?.method ?? "GET").toUpperCase();
        if (url.includes("/api/products/DR100") && method === "GET")
          return json({ drug: [stored], fmcg: [] });
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderAt("/catalog/drugs/DR100");
    expect(await screen.findByText("Paracetamol")).toBeTruthy();
    expect(screen.getByText("500 mg")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Add ingredient" }));
    fireEvent.change(screen.getByLabelText("Name *"), { target: { value: "Zinc" } });
    submitDialog();
    expect(await screen.findByText("Zinc")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Remove Paracetamol" }));
    expect(screen.queryByText("Paracetamol")).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Edit Zinc" }));
    fireEvent.change(screen.getByLabelText("Name *"), { target: { value: "Iron" } });
    fireEvent.change(screen.getByLabelText("Strength"), { target: { value: "10 mg" } });
    submitDialog();
    expect(screen.getByText("Iron")).toBeTruthy();
    expect(screen.getByText("10 mg")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Add ingredient" }));
    fireEvent.change(screen.getByLabelText("Strength"), { target: { value: "20 mg" } });
    fireEvent.submit(document.querySelector("dialog form")!);
    expect(screen.getByText("20 mg")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit 20 mg" }));
    fireEvent.change(screen.getByLabelText("Name *"), { target: { value: "Calcium" } });
    submitDialog();
    expect(screen.getByText("Calcium")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Add interaction" }));
    fireEvent.submit(document.querySelector("dialog form")!);
    expect(screen.getByText("Empty")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Add interaction" }));
    fireEvent.change(screen.getByLabelText("Drug"), { target: { value: "Aspirin" } });
    fireEvent.change(screen.getByLabelText("Route"), { target: { value: "Oral" } });
    submitDialog();
    expect(screen.getByText("Aspirin")).toBeTruthy();
    expect(screen.getByText("Oral")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Remove Empty" }));
    fireEvent.click(screen.getByRole("button", { name: "Remove Aspirin" }));

    fireEvent.click(screen.getByRole("button", { name: "Add use" }));
    fireEvent.change(screen.getByLabelText("Use *"), { target: { value: "Pain" } });
    submitDialog();
    fireEvent.click(screen.getByRole("button", { name: "Add use" }));
    fireEvent.change(screen.getByLabelText("Use *"), { target: { value: "Pain" } });
    submitDialog();
    fireEvent.click(screen.getByRole("button", { name: "Add use" }));
    fireEvent.change(screen.getByLabelText("Use *"), { target: { value: "   " } });
    submitDialog();
    expect(screen.getByRole("button", { name: "Remove Pain 1" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Remove Pain 2" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit Pain 1" }));
    fireEvent.change(screen.getByLabelText("Use *"), { target: { value: "Fever" } });
    submitDialog();
    expect(screen.getByText("Fever")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Remove Fever" }));
    fireEvent.click(screen.getByRole("button", { name: "Remove Pain" }));
    expect(screen.getByText("Empty")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Add fact" }));
    fireEvent.click(screen.getByRole("button", { name: "Cancel", hidden: true } as never));
    expect(document.querySelector("dialog")).toBeNull();
  });

  it("keeps an unknown packaging type in the dropdown", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/products/DR100")) {
          return json({
            drug: [{ ...stored, packagingType: "Crate", qtyUnit: "stone" }],
            fmcg: [],
          });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderAt("/catalog/drugs/DR100");
    expect(((await screen.findByLabelText("Packaging type")) as HTMLSelectElement).value).toBe(
      "Crate",
    );
    expect((screen.getByLabelText("Quantity unit") as HTMLSelectElement).value).toBe("stone");
  });

  it("saves fmcg packaging type, quantity unit, and sell loose from the product section", async () => {
    const bodies: Record<string, unknown>[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const request = input instanceof Request ? input : null;
        const url = requestUrl(input);
        const method = (init?.method ?? request?.method ?? "GET").toUpperCase();
        if (url.includes("/api/v1/catalog/fmcg") && method === "POST") {
          const raw = init?.body ?? (request ? await request.clone().text() : "{}");
          bodies.push(JSON.parse(String(raw || "{}")) as Record<string, unknown>);
          return json({ drug: [], fmcg: [{ productId: "FM200", productName: "Wash" }] }, 201);
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderAt("/catalog/fmcg/new");
    expect(screen.getByLabelText("Quantity")).toBeTruthy();
    expect(screen.getByLabelText("Quantity unit")).toBeTruthy();
    expect(screen.getByLabelText("Packaging type")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit details" }));
    expect(await screen.findByLabelText("Information")).toBeTruthy();
    expect(screen.queryByLabelText("Quantity")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Done" }));
    await waitFor(() => {
      expect(screen.queryByRole("dialog")).toBeNull();
    });
    fireEvent.change(screen.getByLabelText("Product id *"), { target: { value: "FM200" } });
    fireEvent.change(screen.getByLabelText("Product name *"), { target: { value: "Wash" } });
    fireEvent.change(screen.getByLabelText("Packaging type"), { target: { value: "Bottle" } });
    fireEvent.change(screen.getByLabelText("Quantity"), { target: { value: "100" } });
    fireEvent.change(screen.getByLabelText("Quantity unit"), { target: { value: "ml" } });
    fireEvent.click(screen.getByRole("switch", { name: "Sell loose" }));
    fireEvent.click(screen.getByRole("button", { name: "Create product" }));
    await waitFor(() => {
      expect(bodies[0]?.productId).toBe("FM200");
    });
    expect(bodies[0]?.packagingType).toBe("Bottle");
    expect(bodies[0]?.qtyAmount).toBe(100);
    expect(bodies[0]?.qtyUnit).toBe("ml");
    expect(bodies[0]?.looselySellable).toBe(true);
  });

  it("loads an fmcg product with no name and reports a missing product", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/products/FM1")) {
          return json({ drug: [], fmcg: [{ productId: "FM1", productName: "" }] });
        }
        if (url.includes("/api/products/EMPTY")) return json({ drug: [], fmcg: [] });
        if (url.includes("/api/products/GONE")) return json({ detail: "Gone" }, 404);
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderAt("/catalog/fmcg/FM1");
    expect(await screen.findByRole("heading", { name: "FM1" })).toBeTruthy();
    expect(screen.getByText("FMCG")).toBeTruthy();

    cleanup();
    renderAt("/catalog/drugs/EMPTY");
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toContain("Product was not found");
    expect(screen.getByRole("link", { name: "Catalogue" })).toBeTruthy();

    cleanup();
    renderAt("/catalog/drugs/GONE");
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toContain("Gone");
  });

  it("reads missing draft fields and a null product id", async () => {
    const realEmpty = catalogModel.emptyDraft;
    const realFrom = catalogModel.draftFrom;
    const hide = <T extends { fields: object; texts: object; objects: object }>(draft: T): T => ({
      ...draft,
      fields: new Proxy(draft.fields, {
        get(target, key, receiver) {
          if (key === "productId" || key === "productName" || key === "introduction")
            return undefined;
          return Reflect.get(target, key, receiver) as unknown;
        },
      }),
      texts: new Proxy(draft.texts, {
        get(target, key, receiver) {
          if (key === "images") return undefined;
          if (key === "uses") {
            if (new Error().stack?.includes("saveRow")) return undefined;
            return new Proxy(["Pain"], {
              get(rows, prop, rowReceiver) {
                if (prop === "0" && new Error().stack?.includes("initialValues")) return undefined;
                return Reflect.get(rows, prop, rowReceiver) as unknown;
              },
            });
          }
          return Reflect.get(target, key, receiver) as unknown;
        },
      }),
      objects: new Proxy(draft.objects, {
        get(target, key, receiver) {
          if (key === "interactions") return undefined;
          const value = Reflect.get(target, key, receiver) as unknown;
          if (key === "ingredients" && Array.isArray(value)) {
            const rows = value.map(
              (row: Record<string, string>) =>
                new Proxy(row, {
                  get(rowTarget, column, rowReceiver) {
                    if (column === "name") return undefined;
                    return Reflect.get(rowTarget, column, rowReceiver) as unknown;
                  },
                }),
            );
            let reads = 0;
            return new Proxy(rows, {
              get(rowTarget, prop, rowReceiver) {
                if (prop === "length") reads = 0;
                if (prop === "0") {
                  reads += 1;
                  if (reads > 1) return undefined;
                }
                return Reflect.get(rowTarget, prop, rowReceiver) as unknown;
              },
            });
          }
          return value;
        },
      }),
    });
    const emptySpy = vi.spyOn(catalogModel, "emptyDraft").mockImplementation((kind) => {
      if (kind === "fmcg") return null as unknown as ReturnType<typeof realEmpty>;
      return hide(realEmpty(kind));
    });
    const fromSpy = vi
      .spyOn(catalogModel, "draftFrom")
      .mockImplementation((kind, product) => hide(realFrom(kind, product)));
    const bodySpy = vi.spyOn(catalogModel, "productBody").mockReturnValue({});
    try {
      (globalThis as { __nullProductId?: boolean }).__nullProductId = true;
      vi.stubGlobal(
        "fetch",
        vi.fn(async () => json({ detail: "Not found" }, 404)),
      );
      renderAt("/catalog/drugs/DR100");
      expect(await screen.findByRole("alert")).toBeTruthy();
      (globalThis as { __nullProductId?: boolean }).__nullProductId = false;

      cleanup();
      renderAt("/catalog/drugs/new");
      submitPage();
      expect((await screen.findByRole("alert")).textContent).toBe("Product is not valid");

      cleanup();
      vi.stubGlobal(
        "fetch",
        vi.fn(async (input: RequestInfo | URL) => {
          const url = requestUrl(input);
          if (url.includes("/api/products/DR100")) return json({ drug: [stored], fmcg: [] });
          return json({ detail: "Not found" }, 404);
        }),
      );
      renderAt("/catalog/drugs/DR100");
      expect(await screen.findByText("500 mg")).toBeTruthy();
      fireEvent.click(screen.getByRole("button", { name: "Edit Pain" }));
      expect(screen.getByLabelText("Use *")).toBeTruthy();
      fireEvent.click(screen.getByRole("button", { name: "Cancel", hidden: true } as never));
      fireEvent.click(screen.getByRole("button", { name: "Add use" }));
      const useInput = screen.getByLabelText("Use *") as HTMLInputElement;
      Object.defineProperty(useInput, "value", {
        configurable: true,
        get: () => undefined,
      });
      fireEvent.change(useInput);
      submitDialog();
      fireEvent.click(screen.getByRole("button", { name: "Add interaction" }));
      submitDialog();
      fireEvent.click(screen.getByRole("button", { name: "Edit 500 mg" }));

      cleanup();
      renderAt("/catalog/fmcg/new");
      expect(screen.queryByRole("heading", { name: "New FMCG" })).toBeNull();
    } finally {
      (globalThis as { __nullProductId?: boolean }).__nullProductId = false;
      emptySpy.mockRestore();
      fromSpy.mockRestore();
      bodySpy.mockRestore();
    }
  });

  // The store still holds product A when product B cannot be loaded.
  it("never offers to save another product", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) =>
        requestUrl(input).includes("DR100")
          ? json({ drug: [stored], fmcg: [] })
          : json({ detail: "The catalogue is down" }, 500),
      ),
    );
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    const store = createAppStore();
    const open = (id: string) =>
      render(
        <Provider store={store}>
          <MemoryRouter initialEntries={[`/catalog/drugs/${id}`]}>
            <Routes>
              <Route path="/catalog/drugs/:productId" element={<CatalogEditorPage kind="drug" />} />
            </Routes>
          </MemoryRouter>
        </Provider>,
      );
    open("DR100");
    expect(await screen.findByRole("heading", { level: 1, name: "Crocin" })).toBeTruthy();
    cleanup();
    open("DR200");
    expect(await screen.findByText("The catalogue is down")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Save product" })).toBeNull();
    expect(screen.getByRole("heading", { level: 1, name: "DR200" })).toBeTruthy();
  });

  function reconnect() {
    const online = vi.spyOn(navigator, "onLine", "get");
    for (const next of [false, true]) {
      online.mockReturnValue(next);
      fireEvent(window, new Event(next ? "online" : "offline"));
    }
    online.mockRestore();
  }

  it("waits for the server when a product is opened again", async () => {
    const later = held();
    const store = createAppStore();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ drug: [stored], fmcg: [] })),
    );
    await store.dispatch(fetchProduct("DR100"));
    vi.stubGlobal("fetch", later.ask);
    renderAt("/catalog/drugs/DR100", store);
    expect(screen.queryByRole("button", { name: "Save product" })).toBeNull();
    later.send(json({ drug: [{ ...stored, productName: "Crocin 650" }], fmcg: [] }));
    expect(await screen.findByRole("heading", { level: 1, name: "Crocin 650" })).toBeTruthy();
  });

  it("keeps unsaved edits in a refresh, and takes the server after a save", async () => {
    let productName = "Crocin";
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ drug: [{ ...stored, productName }], fmcg: [] })),
    );
    renderAt("/catalog/drugs/DR100");
    const heading = (name: string) => screen.findByRole("heading", { level: 1, name });
    await heading("Crocin");
    const field = screen.getByLabelText(/^Product name/);
    fireEvent.change(field, { target: { value: "Mine" } });
    productName = "Theirs";
    reconnect();
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    expect(field).toHaveProperty("value", "Mine");
    productName = "Mine";
    submitPage();
    expect(await screen.findByText("Saved.")).toBeTruthy();
    productName = "Later";
    reconnect();
    expect(await heading("Later")).toBeTruthy();
  });

  it("keeps what was typed while a save ran, and does not call it saved", async () => {
    let answer: (() => void) | null = null;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        if ((input instanceof Request ? input.method : (init?.method ?? "GET")) !== "GET") {
          await new Promise<void>((resolve) => (answer = resolve));
        }
        return json({ drug: [{ ...stored, productName: "Sent" }], fmcg: [] });
      }),
    );
    renderAt("/catalog/drugs/DR100");
    await screen.findByRole("heading", { level: 1, name: "Sent" });
    const field = screen.getByLabelText(/^Product name/);
    const button = screen.getByRole("button", { name: "Save product" }) as HTMLButtonElement;
    submitPage();
    await waitFor(() => expect(answer).not.toBeNull());
    fireEvent.change(field, { target: { value: "Typed during the save" } });
    answer!();
    await waitFor(() => expect(button.disabled).toBe(false));
    expect(screen.queryByText("Saved.")).toBeNull();
    const before = vi.mocked(fetch).mock.calls.length;
    reconnect();
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(before + 1));
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    expect(field).toHaveProperty("value", "Typed during the save");
  });
});
