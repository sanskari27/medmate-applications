import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import * as prepModel from "@/libs/utils/prep/model";
import { fetchPrep } from "@/store/slices/prep";
import { PrepSheetPage } from "./PrepSheetPage";
import { held } from "../../../test-page";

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

function renderPage(store = createAppStore()) {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={store}>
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

  // fix round 2, T-1
  it("shows no hits of the search before, and says why a search failed", async () => {
    const slow = held();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("q=crocin")) return slow.ask();
        if (url.includes("/api/search")) return json({ drug: [crocin], fmcg: [] });
        return json(emptyList);
      }),
    );
    renderPage();
    const search = await screen.findByRole("combobox", { name: "Add a product" });
    // Also text that stands there only for a moment.
    const seen: (string | null)[] = [];
    const watch = new MutationObserver((changes) => {
      for (const change of changes)
        for (const node of [...change.addedNodes, ...change.removedNodes])
          seen.push(node.textContent);
    });
    watch.observe(document.body, { childList: true, subtree: true });
    fireEvent.change(search, { target: { value: "cr" } });
    expect(await screen.findByRole("option", { name: /Crocin/ })).toBeTruthy();
    fireEvent.change(search, { target: { value: "crocin" } });
    await slow.started();
    // With the old hits still there, Enter would add a product of the search before.
    expect(screen.queryByRole("option")).toBeNull();
    expect(screen.getByText("Searching…")).toBeTruthy();
    const form = search.closest("form")!;
    fireEvent.submit(form);
    expect(screen.queryByRole("rowheader")).toBeNull();
    slow.send(json({ detail: "The catalog is down" }, 503));
    expect(await screen.findByText("The catalog is down")).toBeTruthy();
    watch.disconnect();
    expect(seen.join()).toContain("Searching…");
    expect(seen.join()).not.toContain("No products match.");
    // The keyboard of a phone sends the form and not the key.
    fireEvent.change(search, { target: { value: "cr" } });
    await screen.findByRole("option", { name: /Crocin/ });
    fireEvent.submit(form);
    expect(await screen.findByRole("rowheader", { name: /Crocin/ })).toBeTruthy();
  });

  it("moves through catalog hits with the keyboard", async () => {
    const none = held();
    const first = held();
    const hits = {
      drug: [crocin, { productId: "DR200", productName: "Calpol", marketerName: null, mrp: null }],
      fmcg: [{ productId: "FM1", productName: "Soap", marketerName: "HUL", mrp: 40 }],
    };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/search")) {
          if (url.includes("q=zz")) return none.ask();
          return first.ask.mock.calls.length === 0 ? first.ask() : json(hits);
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
    expect(await screen.findByText("Searching…")).toBeTruthy();
    await none.started();
    // fix round 2, T-1: nobody knows yet that nothing matches.
    expect(screen.queryByText("No products match.")).toBeNull();
    none.send(json({ drug: [], fmcg: [] }));
    expect(await screen.findByText("No products match.")).toBeTruthy();
    fireEvent.keyDown(search, { key: "Enter" });
    fireEvent.keyDown(search, { key: "ArrowUp" });
    fireEvent.submit(search.closest("form")!);
    expect(screen.queryByRole("rowheader")).toBeNull();

    fireEvent.change(search, { target: { value: "cr" } });
    expect(await screen.findByText("Searching…")).toBeTruthy();
    first.send(json(hits));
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

  it("saves a prep row without sell-loose fields", async () => {
    const bodies: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        if (requestMethod(input, init) === "PUT" && url.includes("/api/v1/inventory-prep/list-1")) {
          bodies.push(await requestBody(input, init));
          return json(emptyList);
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
                  expiry: "2027-06",
                  qty: 1,
                  free: 0,
                  rate: "10.00",
                  mrp: 12,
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
    expect(screen.queryByRole("checkbox", { name: "Sell loose for Crocin" })).toBeNull();
    expect(screen.queryByRole("textbox", { name: "Tablets per strip for Crocin" })).toBeNull();
    fireEvent.change(screen.getByLabelText("Qty for Crocin"), { target: { value: "2" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await waitFor(() => expect(bodies).toHaveLength(1));
    expect(bodies[0]).not.toContain("sellLoose");
    expect(bodies[0]).not.toContain("unitsPerPack");
  });

  // The store still holds list A when list B cannot be loaded.
  it("never shows or saves the rows of another list", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) =>
        requestUrl(input).includes("/list-1")
          ? json(emptyList)
          : json({ detail: "This list cannot be read" }, 500),
      ),
    );
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    const store = createAppStore();
    const open = (id: string) =>
      render(
        <Provider store={store}>
          <MemoryRouter initialEntries={[`/inventory-prep/${id}`]}>
            <Routes>
              <Route path="/inventory-prep/:listId" element={<PrepSheetPage />} />
            </Routes>
          </MemoryRouter>
        </Provider>,
      );
    open("list-1");
    expect(await screen.findByRole("heading", { name: "City opening" })).toBeTruthy();
    cleanup();
    open("list-2");
    expect(await screen.findByText("This list cannot be read")).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "City opening" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Save" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Export CSV" })).toBeNull();
  });

  const version = (name: string) => ({ list: { ...emptyList.list, name } });
  function reconnect() {
    const online = vi.spyOn(navigator, "onLine", "get");
    for (const next of [false, true]) {
      online.mockReturnValue(next);
      fireEvent(window, new Event(next ? "online" : "offline"));
    }
    online.mockRestore();
  }

  it("waits for the rows of the server when a list is opened again", async () => {
    const later = held();
    const store = createAppStore();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(version("Old name"))),
    );
    await store.dispatch(fetchPrep("list-1"));
    vi.stubGlobal("fetch", later.ask);
    renderPage(store);
    // Old rows on the screen would be written over the rows of a colleague.
    expect(screen.queryByLabelText("List name")).toBeNull();
    expect(screen.queryByRole("button", { name: "Save" })).toBeNull();
    later.send(json(version("New name")));
    expect(await screen.findByLabelText("List name")).toHaveProperty("value", "New name");
  });

  it("takes the rows of a refresh, but never over unsaved edits", async () => {
    let name = "First";
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(version(name))),
    );
    renderPage();
    const field = (await screen.findByLabelText("List name")) as HTMLInputElement;
    expect(field.value).toBe("First");
    name = "Second";
    reconnect();
    await waitFor(() => expect(field.value).toBe("Second"));
    fireEvent.change(field, { target: { value: "Mine" } });
    name = "Third";
    reconnect();
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(3));
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    expect(field.value).toBe("Mine");
  });

  it("takes a refresh that waited as soon as nothing is unsaved", async () => {
    let name = "First";
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json(version(name))),
    );
    renderPage();
    const field = (await screen.findByLabelText("List name")) as HTMLInputElement;
    fireEvent.change(field, { target: { value: "Mine" } });
    name = "Theirs";
    reconnect();
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    expect(field.value).toBe("Mine");
    fireEvent.change(field, { target: { value: "First" } });
    await waitFor(() => expect(field.value).toBe("Theirs"));
    expect(screen.queryByText("Unsaved")).toBeNull();
  });

  // The rename loads the list with the old rows. If the last load fails, those must not return.
  it("keeps the saved rows when the load after a rename and save fails", async () => {
    const row = {
      position: 1,
      productId: "DR100",
      productName: "Crocin",
      batchNo: "OLD",
      expiry: "2027-01",
      qty: 1,
      free: 0,
      rate: "10",
      mrp: "25",
      gst: 12,
    };
    const list = { ...emptyList.list, lines: [row] };
    let name = list.name;
    let written = false;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const method = requestMethod(input, init);
        if (method === "PUT") {
          written = true;
          return json({ list: { ...list, name: "Renamed", lines: [{ ...row, batchNo: "NEW" }] } });
        }
        if (method === "PATCH") name = "Renamed";
        if (!requestUrl(input).includes("/list-1")) return json({ lists: [] });
        return written ? json({ detail: "Down" }, 500) : json({ list: { ...list, name } });
      }),
    );
    renderPage();
    fireEvent.change(await screen.findByLabelText("List name"), { target: { value: "Renamed" } });
    setField("Batch", "NEW");
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    expect(await screen.findByText("Saved.")).toBeTruthy();
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    expect(screen.getByLabelText("List name")).toHaveProperty("value", "Renamed");
    expect(screen.getByDisplayValue("NEW")).toBeTruthy();
    expect(screen.queryByDisplayValue("OLD")).toBeNull();
  });

  it("keeps what was typed while a save ran as unsaved", async () => {
    let answer: (() => void) | null = null;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        if (requestMethod(input, init) === "PUT") {
          await new Promise<void>((resolve) => (answer = resolve));
        }
        return json(emptyList);
      }),
    );
    renderPage();
    const field = await screen.findByLabelText("List name");
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await waitFor(() => expect(answer).not.toBeNull());
    fireEvent.change(field, { target: { value: "Typed during the save" } });
    answer!();
    expect(await screen.findByRole("button", { name: "Save" })).toBeTruthy();
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    expect(field).toHaveProperty("value", "Typed during the save");
    expect(screen.getByText("Unsaved")).toBeTruthy();
    expect(screen.queryByText("Saved.")).toBeNull();
  });

  it("takes no half saved list while a rename and save run", async () => {
    let name = "First";
    let answer: (() => void) | null = null;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const method = requestMethod(input, init);
        if (method === "PATCH") name = "Second";
        if (method === "PUT") await new Promise<void>((resolve) => (answer = resolve));
        return json(requestUrl(input).includes("/list-1") ? version(name) : { lists: [] });
      }),
    );
    renderPage();
    const field = await screen.findByLabelText("List name");
    fireEvent.change(field, { target: { value: "Second" } });
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
    await waitFor(() => expect(answer).not.toBeNull());
    // The first name again: the form looks unchanged, but the server has the second name by now.
    fireEvent.change(field, { target: { value: "First" } });
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    expect(field).toHaveProperty("value", "First");
    answer!();
    expect(await screen.findByText("Unsaved")).toBeTruthy();
    expect(field).toHaveProperty("value", "First");
  });
});
