import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import * as prepModel from "@/libs/utils/prep/model";
import { PrepSheetPage } from "./PrepSheetPage";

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

const emptyList = {
  list: { id: "list-1", name: "City opening", updatedAt: "2026-11-15T08:00:00Z", lines: [] },
};

const crocin = {
  productId: "DR100",
  productName: "Crocin",
  displayName: null,
  marketerName: "GSK",
  mrp: 25,
};

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

function requestMethod(input: RequestInfo | URL, init?: RequestInit) {
  if (init?.method) return init.method;
  if (input instanceof Request) return input.method;
  return "GET";
}

async function requestBody(input: RequestInfo | URL, init?: RequestInit) {
  if (typeof init?.body === "string") return init.body;
  if (input instanceof Request) return input.clone().text();
  return "";
}

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderPage() {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={["/inventory-prep/list-1"]}>
        <Routes>
          <Route path="/inventory-prep/:listId" element={<PrepSheetPage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
}

const originalScroll = Element.prototype.scrollIntoView;

function csvResponse() {
  return new Response("product,batch\n", {
    status: 200,
    headers: { "content-type": "text/plain" },
  });
}

function stubDownload() {
  const prevCreate = URL.createObjectURL;
  const prevRevoke = URL.revokeObjectURL;
  const prevClick = HTMLAnchorElement.prototype.click;
  URL.createObjectURL = vi.fn(() => "blob:csv");
  URL.revokeObjectURL = vi.fn();
  HTMLAnchorElement.prototype.click = function () {
    if (this.hasAttribute("download")) return;
    return prevClick.call(this);
  };
  return () => {
    if (prevCreate) URL.createObjectURL = prevCreate;
    else Reflect.deleteProperty(URL, "createObjectURL");
    if (prevRevoke) URL.revokeObjectURL = prevRevoke;
    else Reflect.deleteProperty(URL, "revokeObjectURL");
    HTMLAnchorElement.prototype.click = prevClick;
  };
}

function setField(label: string, value: string) {
  const input = screen.getByLabelText(`${label} for Crocin`) as HTMLInputElement;
  const type = input.type;
  input.type = "text";
  const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value")?.set;
  setter?.call(input, value);
  fireEvent.change(input);
  input.type = type;
}

function setGst(value: string) {
  const select = screen.getByLabelText("GST for Crocin") as HTMLSelectElement;
  if (![...select.options].some((option) => option.value === value)) {
    const option = document.createElement("option");
    option.value = value;
    select.append(option);
  }
  fireEvent.change(select, { target: { value } });
}

async function expectProblem(action: string, message: string) {
  fireEvent.click(screen.getByRole("button", { name: action }));
  await waitFor(() => {
    expect(screen.getByRole("alert").textContent).toContain(message);
  });
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
  if (originalScroll) Element.prototype.scrollIntoView = originalScroll;
  else Reflect.deleteProperty(Element.prototype, "scrollIntoView");
});

describe("PrepSheetPage", () => {
  it("adds a search hit, keeps focus, saves a blank batch, and deletes the row", async () => {
    const saved: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = requestMethod(input, init);
        if (url.includes("/api/search")) return json({ drug: [crocin], fmcg: [] });
        if (method === "PUT") {
          saved.push(await requestBody(input, init));
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              updatedAt: "2026-11-15T08:00:00Z",
              lines: [
                {
                  position: 1,
                  productId: "DR100",
                  productName: "Crocin",
                  batchNo: null,
                  expiry: null,
                  qty: null,
                  free: null,
                  rate: null,
                  mrp: 25,
                  gst: null,
                },
              ],
            },
          });
        }
        if (url.includes("/api/v1/inventory-prep/list-1")) return json(emptyList);
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderPage();
    const search = await screen.findByRole("combobox", { name: "Add a product" });
    fireEvent.change(search, { target: { value: "cr" } });
    fireEvent.click(await screen.findByRole("option", { name: /Crocin/ }));
    expect(await screen.findByRole("rowheader", { name: /Crocin/ })).toBeTruthy();
    expect((search as HTMLInputElement).value).toBe("");
    await waitFor(() => {
      expect(document.activeElement).toBe(search);
    });

    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await waitFor(() => {
      expect(saved.some((body) => body.includes('"batchNo":null'))).toBe(true);
    });

    fireEvent.click(screen.getByRole("button", { name: "Delete Crocin" }));
    expect(screen.queryByRole("rowheader", { name: /Crocin/ })).toBeNull();
  });

  it("shows an export problem for a saved row", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/export")) {
          return json({ detail: "Row 1: Product was not found" }, 400);
        }
        if (url.includes("/api/v1/inventory-prep/list-1")) {
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              updatedAt: "2026-11-15T08:00:00Z",
              lines: [
                {
                  position: 1,
                  productId: "DR100",
                  productName: "Crocin",
                  batchNo: "B1",
                  expiry: "2027-01",
                  qty: 10,
                  free: 0,
                  rate: 12.5,
                  mrp: 25,
                  gst: 12,
                },
              ],
            },
          });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderPage();
    expect(await screen.findByRole("rowheader", { name: /Crocin/ })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toContain("Row 1: Product was not found");
  });

  it("moves through catalog hits with the keyboard", async () => {
    let release: ((value: Response) => void) | null = null;
    let held = false;
    const hits = {
      drug: [crocin, { productId: "DR200", productName: "Calpol", marketerName: null, mrp: null }],
      fmcg: [{ productId: "FM1", productName: "Soap", marketerName: "HUL", mrp: 40 }],
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/search")) {
          if (url.includes("q=zz")) return json({ drug: [], fmcg: [] });
          if (!held) {
            held = true;
            return new Promise<Response>((resolve) => {
              release = resolve;
            });
          }
          return json(hits);
        }
        if (url.includes("/api/v1/inventory-prep/list-1")) return json(emptyList);
        return json({ detail: "Not found" }, 404);
      }),
    );
    const scroll = vi.fn();
    Element.prototype.scrollIntoView = scroll;
    renderPage();
    const search = await screen.findByRole("combobox", { name: "Add a product" });
    fireEvent.change(search, { target: { value: "c" } });
    expect(await screen.findByText("Type one more character to search.")).toBeTruthy();
    fireEvent.keyDown(search, { key: "ArrowDown" });

    fireEvent.change(search, { target: { value: "zz" } });
    expect(await screen.findByText("No products match.")).toBeTruthy();
    fireEvent.keyDown(search, { key: "Enter" });
    fireEvent.keyDown(search, { key: "ArrowUp" });
    fireEvent.submit(search.closest("form")!);
    expect(screen.queryByRole("rowheader")).toBeNull();

    fireEvent.change(search, { target: { value: "cr" } });
    expect(await screen.findByText("Searching…")).toBeTruthy();
    await act(async () => {
      release?.(json(hits));
    });
    expect(await screen.findByRole("option", { name: /Soap/ })).toBeTruthy();
    expect(screen.getByText("FMCG")).toBeTruthy();
    expect(screen.getByText("—")).toBeTruthy();

    const options = screen.getAllByRole("option");
    fireEvent.keyDown(search, { key: "a" });
    fireEvent.keyDown(search, { key: "ArrowDown" });
    expect(scroll).toHaveBeenCalled();
    fireEvent.keyDown(search, { key: "ArrowUp" });
    fireEvent.keyDown(search, { key: "Enter", isComposing: true });
    fireEvent.keyDown(search, { key: "Unidentified", keyCode: 229 });
    fireEvent.mouseDown(options[2]);
    fireEvent.mouseEnter(options[2]);
    fireEvent.keyDown(search, { key: "Enter" });
    expect(await screen.findByRole("rowheader", { name: /Soap/ })).toBeTruthy();

    fireEvent.change(search, { target: { value: "cr" } });
    fireEvent.click(await screen.findByRole("option", { name: /Crocin/ }));
    fireEvent.change(search, { target: { value: "cr" } });
    fireEvent.click(await screen.findByRole("option", { name: /Crocin/ }));
    expect((await screen.findByRole("alert")).textContent).toContain(
      "This product and batch is already on the list",
    );
    fireEvent.change(screen.getByLabelText("Batch for Crocin"), { target: { value: "B1" } });
    fireEvent.change(search, { target: { value: "cr" } });
    fireEvent.keyDown(search, { key: "Escape" });
    expect((search as HTMLInputElement).value).toBe("");
    fireEvent.change(search, { target: { value: "cr" } });
    fireEvent.click(await screen.findByRole("option", { name: /Calpol/ }));
    expect(await screen.findByRole("rowheader", { name: /Calpol/ })).toBeTruthy();
    fireEvent.submit(search.closest("form")!);
  });

  it("checks every line problem, then renames and exports", async () => {
    const restoreDownload = stubDownload();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = requestMethod(input, init).toUpperCase();
        if (url.includes("/api/search")) return json({ drug: [crocin], fmcg: [] });
        if (method === "PATCH") {
          const body = JSON.parse(await requestBody(input, init)) as { name: string };
          return json({
            list: {
              id: "list-1",
              name: body.name,
              lineCount: 1,
              updatedAt: "2026-11-15T08:00:00Z",
            },
          });
        }
        if (method === "PUT") {
          const body = JSON.parse(await requestBody(input, init)) as {
            lines: Record<string, unknown>[];
          };
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              updatedAt: "nope",
              lines: body.lines.map((line, index) => ({ position: index + 1, ...line })),
            },
          });
        }
        if (url.includes("/export")) return csvResponse();
        if (url.includes("/api/v1/inventory-prep/list-1")) {
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              updatedAt: "nope",
              lines: [
                {
                  position: 1,
                  productId: "DR100",
                  productName: "Crocin",
                  batchNo: null,
                  expiry: null,
                  qty: null,
                  free: null,
                  rate: null,
                  mrp: null,
                  gst: null,
                },
              ],
            },
          });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderPage();
    expect(await screen.findByRole("rowheader", { name: /Crocin/ })).toBeTruthy();
    expect((screen.getByLabelText("MRP for Crocin") as HTMLInputElement).value).toBe("");
    fireEvent.click(screen.getByRole("button", { name: "Delete Crocin" }));
    await expectProblem("Export CSV", "Add at least one row");

    const search = screen.getByRole("combobox", { name: "Add a product" });
    fireEvent.change(search, { target: { value: "cr" } });
    fireEvent.click(await screen.findByRole("option", { name: /Crocin/ }));
    expect(await screen.findByRole("rowheader", { name: /Crocin/ })).toBeTruthy();
    fireEvent.change(search, { target: { value: "cr" } });
    fireEvent.click(await screen.findByRole("option", { name: /Crocin/ }));
    expect((await screen.findByRole("alert")).textContent).toContain(
      "This product and batch is already on the list",
    );

    setField("Batch", "B".repeat(41));
    expect(screen.getByText("Unsaved")).toBeTruthy();
    await expectProblem("Save", "Row 1: Batch number is not valid");
    setField("Batch", "B1");
    setField("Expiry", "2027-13");
    await expectProblem("Export CSV", "Row 1: Expiry is not valid");
    await expectProblem("Save", "Row 1: Expiry is not valid");
    setField("Expiry", "2027-01");
    setField("Qty", "1.5");
    await expectProblem("Save", "Row 1: Quantity must be a whole number");
    setField("Qty", "1");
    setField("Free", "x");
    await expectProblem("Save", "Row 1: Quantity must be a whole number");
    setField("Free", "0");
    setField("Rate", "1.234");
    await expectProblem("Save", "Row 1: Rate is not valid");
    setField("Rate", "10");
    setField("MRP", "nope");
    await expectProblem("Save", "Row 1: MRP is not valid");
    setField("MRP", "25");
    setGst("9");
    await expectProblem("Save", "Row 1: GST percent is not recognised");
    setGst("12");

    fireEvent.change(search, { target: { value: "cr" } });
    fireEvent.click(await screen.findByRole("option", { name: /Crocin/ }));
    fireEvent.change(screen.getAllByLabelText("Batch for Crocin")[1], { target: { value: "B1" } });
    await expectProblem("Save", "This product and batch is already on the list");
    fireEvent.click(screen.getAllByRole("button", { name: "Delete Crocin" })[1]);

    setField("Batch", "");
    await expectProblem("Export CSV", "Row 1: Batch number is required");
    setField("Batch", "B1");
    setField("Expiry", "");
    await expectProblem("Export CSV", "Row 1: Expiry is not valid");
    setField("Expiry", "2027-01");
    setField("Qty", "");
    await expectProblem("Export CSV", "Row 1: Quantity must be a whole number");
    setField("Qty", "0");
    setField("Free", "");
    await expectProblem("Export CSV", "Row 1: Quantity must be a whole number");
    setField("Free", "0");
    await expectProblem("Export CSV", "Row 1: Add at least one unit");
    setField("Free", "1");
    setField("Rate", "");
    await expectProblem("Export CSV", "Row 1: Rate is not valid");
    setField("Rate", "10");
    setField("MRP", "");
    await expectProblem("Export CSV", "Row 1: MRP is not valid");
    setField("MRP", "25");
    setGst("");
    await expectProblem("Export CSV", "Row 1: GST percent is not recognised");
    setGst("5");
    fireEvent.change(screen.getByLabelText("List name"), { target: { value: "Night round" } });
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));
    expect(await screen.findByText("Exported.")).toBeTruthy();
    expect(URL.createObjectURL).toHaveBeenCalled();
    restoreDownload();
  });

  it("asks before leaving a dirty sheet", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = requestMethod(input, init).toUpperCase();
        if (method === "PATCH") {
          const body = JSON.parse(await requestBody(input, init)) as { name: string };
          return json({
            list: {
              id: "list-1",
              name: body.name,
              lineCount: 1,
              updatedAt: "2026-11-15T08:00:00Z",
            },
          });
        }
        if (method === "PUT") {
          const body = JSON.parse(await requestBody(input, init)) as {
            lines: Record<string, unknown>[];
          };
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              updatedAt: "2026-11-15T08:00:00Z",
              lines: body.lines.map((line, index) => ({ position: index + 1, ...line })),
            },
          });
        }
        if (url.includes("/api/v1/inventory-prep/list-1")) {
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              updatedAt: "2026-11-15T08:00:00Z",
              lines: [
                {
                  position: 1,
                  productId: "DR100",
                  productName: "Crocin",
                  batchNo: "B1",
                  expiry: "2027-01",
                  qty: 1,
                  free: 0,
                  rate: 10,
                  mrp: 25,
                  gst: 12,
                },
              ],
            },
          });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    function renderSheet() {
      sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
      return render(
        <Provider store={createAppStore()}>
          <MemoryRouter initialEntries={["/inventory-prep/list-1"]}>
            <Routes>
              <Route path="/inventory-prep/:listId" element={<PrepSheetPage />} />
              <Route path="/inventory-prep" element={<p>Lists home</p>} />
            </Routes>
          </MemoryRouter>
        </Provider>,
      );
    }

    renderSheet();
    expect(await screen.findByRole("rowheader", { name: /Crocin/ })).toBeTruthy();
    setField("Qty", "bad");
    const leaving = new Event("beforeunload", { cancelable: true });
    window.dispatchEvent(leaving);
    expect(leaving.defaultPrevented).toBe(true);
    document.dispatchEvent(new MouseEvent("click", { bubbles: true }));
    fireEvent.click(screen.getByRole("link", { name: "Lists" }));
    fireEvent.click(document.querySelector("[data-slot=modal-overlay]")!);
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(screen.getByRole("link", { name: "Lists" }));
    fireEvent.click(
      within(await screen.findByRole("dialog", { name: "Save this list?" })).getByRole("button", {
        name: "Stay",
      }),
    );
    fireEvent.click(screen.getByRole("link", { name: "Lists" }));
    fireEvent.click(
      within(await screen.findByRole("dialog", { name: "Save this list?" })).getByRole("button", {
        name: "Leave",
      }),
    );
    expect(await screen.findByText("Lists home")).toBeTruthy();

    cleanup();
    renderSheet();
    expect(await screen.findByRole("rowheader", { name: /Crocin/ })).toBeTruthy();
    setField("Qty", "bad");
    fireEvent.click(screen.getByRole("link", { name: "Lists" }));
    fireEvent.click(
      within(await screen.findByRole("dialog", { name: "Save this list?" })).getByRole("button", {
        name: "Save",
      }),
    );
    expect((await screen.findByRole("alert")).textContent).toContain(
      "Row 1: Quantity must be a whole number",
    );
    expect(screen.getByRole("dialog", { name: "Save this list?" })).toBeTruthy();
    fireEvent.click(
      within(screen.getByRole("dialog", { name: "Save this list?" })).getByRole("button", {
        name: "Stay",
      }),
    );
    setField("Qty", "2");
    fireEvent.change(screen.getByLabelText("List name"), { target: { value: "Night round" } });
    fireEvent.click(screen.getByRole("link", { name: "Lists" }));
    fireEvent.click(
      within(await screen.findByRole("dialog", { name: "Save this list?" })).getByRole("button", {
        name: "Save",
      }),
    );
    expect(await screen.findByText("Lists home")).toBeTruthy();
  });

  it("reports a save problem and a missing list", async () => {
    const problems = ["Row 1: Bad batch", "Nope", "Row 9: Missing"];
    Element.prototype.scrollIntoView = vi.fn();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = requestMethod(input, init).toUpperCase();
        if (method === "PUT" || url.includes("/export")) {
          return json({ detail: problems.shift() ?? "Nope" }, 400);
        }
        if (url.includes("/api/v1/inventory-prep/list-1")) {
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              updatedAt: "2026-11-15T08:00:00Z",
              lines: [
                {
                  position: 1,
                  productId: "DR100",
                  productName: "Crocin",
                  batchNo: "B1",
                  expiry: "2027-01",
                  qty: 1,
                  free: 0,
                  rate: 10,
                  mrp: 25,
                  gst: 12,
                },
              ],
            },
          });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderPage();
    expect(await screen.findByRole("rowheader", { name: /Crocin/ })).toBeTruthy();
    setField("Batch", "B2");
    await expectProblem("Save", "Row 1: Bad batch");
    expect(Element.prototype.scrollIntoView).toHaveBeenCalled();
    await expectProblem("Export CSV", "Nope");
    setField("Batch", "B3");
    await expectProblem("Save", "Row 9: Missing");

    cleanup();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Missing list" }, 404)),
    );
    renderPage();
    expect((await screen.findByRole("alert")).textContent).toContain("Missing list");

    cleanup();
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/bare"]}>
          <Routes>
            <Route path="/bare" element={<PrepSheetPage />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Loading the list.")).toBeTruthy();
  });

  it("ignores a search hit that disappears before enter", async () => {
    const hit = { kind: "drug" as const, ...crocin, mrp: "25.00" };
    const hits = new Proxy([hit], {
      get(target, prop, receiver) {
        if (prop === "0" && new Error().stack?.includes("onSearchKey")) return undefined;
        return Reflect.get(target, prop, receiver) as unknown;
      },
    });
    vi.spyOn(prepModel, "hitsOf").mockReturnValue(hits);
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/search")) return json({ drug: [crocin], fmcg: [] });
        if (url.includes("/api/v1/inventory-prep/list-1")) return json(emptyList);
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderPage();
    const search = await screen.findByRole("combobox", { name: "Add a product" });
    fireEvent.change(search, { target: { value: "cr" } });
    expect(await screen.findByRole("option", { name: /Crocin/ })).toBeTruthy();
    fireEvent.keyDown(search, { key: "Enter" });
    expect(screen.queryByRole("rowheader")).toBeNull();
    vi.mocked(prepModel.hitsOf).mockRestore();
  });

  it("requires tablets per strip when a row is sold loose", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/inventory-prep/list-1")) {
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              updatedAt: "2026-11-15T08:00:00Z",
              lines: [
                {
                  position: 1,
                  productId: "DR100",
                  productName: "Crocin",
                  batchNo: "B1",
                  expiry: "2027-06",
                  qty: 1,
                  free: 0,
                  rate: "10.00",
                  mrp: 12,
                  gst: 12,
                  sellLoose: true,
                  unitsPerPack: 10,
                },
                {
                  position: 2,
                  productId: "DR200",
                  productName: "Calpol",
                  batchNo: "B2",
                  expiry: "2027-07",
                  qty: 1,
                  free: 0,
                  rate: "8.00",
                  mrp: 10,
                  gst: 5,
                  sellLoose: false,
                  unitsPerPack: null,
                },
              ],
            },
          });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderPage();
    const pack = await screen.findByRole("textbox", { name: "Tablets per strip for Crocin" });
    expect((pack as HTMLInputElement).value).toBe("10");
    fireEvent.change(pack, { target: { value: "1" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(await screen.findByText("Row 1: Tablets per strip must be from 2 to 999")).toBeTruthy();
    fireEvent.change(pack, { target: { value: "1000" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(screen.getByText("Row 1: Tablets per strip must be from 2 to 999")).toBeTruthy();
    fireEvent.change(pack, { target: { value: "" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(screen.getByText("Row 1: Tablets per strip must be from 2 to 999")).toBeTruthy();
    fireEvent.change(pack, { target: { value: "10" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Sell loose for Calpol" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Sell loose for Crocin" }));
    expect((pack as HTMLInputElement).value).toBe("");
  });
});
