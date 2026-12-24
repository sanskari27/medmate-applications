import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter, Route, Routes, useParams } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { PrepListPage } from "./PrepListPage";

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

function Opened() {
  const { listId } = useParams();
  return <div>Opened {listId}</div>;
}

function renderPage(path = "/inventory-prep") {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/inventory-prep" element={<PrepListPage />} />
          <Route path="/inventory-prep/:listId" element={<Opened />} />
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

describe("PrepListPage", () => {
  it("creates a list, shows an empty account, and opens a row", async () => {
    const bodies: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = requestMethod(input, init);
        if (method === "POST" && url.includes("/api/v1/inventory-prep")) {
          bodies.push(await requestBody(input, init));
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              lineCount: 0,
              updatedAt: "2026-11-15T08:00:00Z",
            },
          });
        }
        if (url.includes("/api/v1/inventory-prep")) {
          return json({
            lists: [
              {
                id: "list-9",
                name: "Ward stock",
                lineCount: 4,
                updatedAt: "2026-11-15T08:00:00Z",
              },
            ],
          });
        }
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderPage();
    expect(await screen.findByRole("link", { name: "Ward stock" })).toBeTruthy();
    fireEvent.click(screen.getByRole("link", { name: "Ward stock" }));
    expect(await screen.findByText("Opened list-9")).toBeTruthy();
    cleanup();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = requestMethod(input, init);
        if (method === "POST") {
          bodies.push(await requestBody(input, init));
          return json({
            list: {
              id: "list-1",
              name: "City opening",
              lineCount: 0,
              updatedAt: "2026-11-15T08:00:00Z",
            },
          });
        }
        if (url.includes("/api/v1/inventory-prep")) return json({ lists: [] });
        return json({ detail: "Not found" }, 404);
      }),
    );
    renderPage();
    expect(await screen.findByText("No lists yet")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "City opening" } });
    fireEvent.click(screen.getByRole("button", { name: "Create" }));
    expect(await screen.findByText("Opened list-1")).toBeTruthy();
    expect(bodies.some((body) => body.includes("City opening"))).toBe(true);
  });

  // 04 AC-5
  it("keeps the search in the address", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          lists: [{ id: "list-9", name: "Ward stock", lineCount: 1, updatedAt: "2026-11-15" }],
        }),
      ),
    );
    renderPage("/inventory-prep?q=zz");
    expect(await screen.findByText("No lists match these filters")).toBeTruthy();
    fireEvent.click(screen.getAllByRole("button", { name: "Clear filters" })[0]);
    expect(await screen.findByRole("link", { name: "Ward stock" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search lists"), { target: { value: "ward" } });
    fireEvent.submit(screen.getByLabelText("Search lists").closest("form")!);
    expect(screen.getByRole("link", { name: "Ward stock" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Delete Ward stock" }));
    expect(document.querySelector("dialog")!.textContent).toContain("its 1 row are removed");
  });

  it("renames a list, deletes it, and shows create and load problems", async () => {
    let row = {
      id: "list-9",
      name: "Ward stock",
      lineCount: 4,
      updatedAt: "not-a-date",
    };
    let lists = [row];
    const failCreate = true;
    let failRename = false;
    let failDelete = false;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = requestMethod(input, init).toUpperCase();
        if (method === "POST") {
          if (failCreate) return json({ detail: "Name is taken" }, 409);
          return json({
            list: { id: "list-1", name: "City opening", lineCount: 0, updatedAt: row.updatedAt },
          });
        }
        if (method === "PATCH") {
          const body = JSON.parse(await requestBody(input, init)) as { name: string };
          if (failRename) return json({ detail: "Name is taken" }, 409);
          row = { ...row, name: body.name };
          lists = [row];
          return json({ list: { ...row } });
        }
        if (method === "DELETE") {
          if (failDelete) return json({ detail: "Could not delete the list." }, 500);
          lists = [];
          return new Response(null, { status: 204 });
        }
        if (method === "GET" && /inventory-prep\/[^/?]+$/.test(url)) {
          return json({
            list: { id: row.id, name: row.name, updatedAt: row.updatedAt, lines: [] },
          });
        }
        if (url.includes("/api/v1/inventory-prep")) return json({ lists });
        return json({ detail: "Not found" }, 404);
      }),
    );

    renderPage();
    expect(await screen.findByText("not-a-date")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "City opening" } });
    fireEvent.click(screen.getByRole("button", { name: "Create" }));
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toBe("Name is taken");

    fireEvent.click(screen.getByRole("button", { name: /^Rename/ }));
    fireEvent.change(document.getElementById("rename-list-9")!, {
      target: { value: "Night stock" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Save name" }));
    expect(await screen.findByRole("link", { name: "Night stock" })).toBeTruthy();

    failRename = true;
    fireEvent.click(screen.getByRole("button", { name: /^Rename/ }));
    fireEvent.change(document.getElementById("rename-list-9")!, { target: { value: "Nope" } });
    fireEvent.click(screen.getByRole("button", { name: "Save name" }));
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toBe("Name is taken");

    const open = () => fireEvent.click(screen.getByRole("button", { name: "Delete Night stock" }));
    const press = (name: string) =>
      fireEvent.click(screen.getByRole("button", { name, hidden: true }));
    open();
    expect(document.querySelector("dialog")!.textContent).toContain("Night stock and its 4 rows");
    press("Go back");
    await waitFor(() => expect(document.querySelector("dialog")).toBeNull());

    failDelete = true;
    open();
    press("Delete list");
    expect(await screen.findByText("Could not delete the list.")).toBeTruthy();
    failDelete = false;
    press("Delete list");
    expect(await screen.findByText("No lists yet")).toBeTruthy();

    cleanup();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Offline" }, 500)),
    );
    renderPage();
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toContain("Offline");
  });
});
