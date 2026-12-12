import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { AppSectionsPage } from "./AppSectionsPage";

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
    subtypes: ["sales"],
    permissions: [],
    pinSetupRequired: false,
  },
};

const everyday = {
  id: "section-1",
  title: "Everyday care",
  position: 1,
  image: { contentType: "image/png", url: "http://127.0.0.1/section.png" },
  banner: { contentType: "image/webp", url: "http://127.0.0.1/banner.png" },
  categories: [
    {
      id: "category-1",
      category: "Pain",
      position: 0,
      images: [{ id: "image-1", contentType: "image/jpeg", url: "http://127.0.0.1/pain.png" }],
    },
  ],
};

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

function requestMethod(input: RequestInfo | URL, init?: RequestInit) {
  const method = init?.method ?? (input instanceof Request ? input.method : "GET");
  return method.toUpperCase();
}

function renderPage() {
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
  return render(
    <Provider store={createAppStore()}>
      <AppSectionsPage />
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("AppSectionsPage", () => {
  it("lists a category tile and opens the editor", async () => {
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/catalog/categories")) {
          return Response.json({ categories: ["Pain", "Skin"] });
        }
        if (url.includes("/api/v1/app-sections")) {
          return Response.json({
            sections: [
              {
                id: "section-1",
                title: "Everyday care",
                position: 1,
                image: { contentType: "image/png", url: "http://127.0.0.1/section.png" },
                banner: { contentType: "image/webp", url: "http://127.0.0.1/banner.png" },
                categories: [
                  {
                    id: "category-1",
                    category: "Pain",
                    position: 0,
                    images: [
                      {
                        id: "image-1",
                        contentType: "image/jpeg",
                        url: "http://127.0.0.1/pain.png",
                      },
                    ],
                  },
                ],
              },
            ],
          });
        }
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );

    render(
      <Provider store={createAppStore()}>
        <AppSectionsPage />
      </Provider>,
    );

    expect(await screen.findByText("Everyday care")).toBeTruthy();
    expect(screen.getByText("Pain")).toBeTruthy();
    expect(screen.getByText("Position 1")).toBeTruthy();
    expect(document.querySelectorAll("article img")).toHaveLength(3);
    fireEvent.click(screen.getByRole("button", { name: "Edit" }));
    expect(await screen.findByRole("heading", { name: "Edit section" })).toBeTruthy();
    expect(screen.getByLabelText("Name")).toBeTruthy();
    expect(screen.getByLabelText("Banner")).toBeTruthy();
    expect((screen.getByLabelText("Category") as HTMLSelectElement).value).toBe("Pain");
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    await waitFor(() => {
      expect(screen.queryByRole("heading", { name: "Edit section" })).toBeNull();
    });
  });

  it("shows an empty shelf, a failed load, and a section with several categories", async () => {
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/catalog/categories")) {
          return Response.json({ detail: "Categories are down" }, { status: 500 });
        }
        if (url.includes("/api/v1/app-sections")) {
          return Response.json({
            sections: [
              {
                ...everyday,
                categories: [],
              },
              {
                ...everyday,
                id: "section-2",
                title: "Skin care",
                position: 4,
                categories: [
                  {
                    id: "category-2",
                    category: "Skin",
                    position: 0,
                    images: [
                      {
                        id: "image-2",
                        contentType: "image/jpeg",
                        url: "http://127.0.0.1/skin.png",
                      },
                      {
                        id: "image-3",
                        contentType: "image/jpeg",
                        url: "http://127.0.0.1/skin-2.png",
                      },
                    ],
                  },
                  { id: "category-3", category: "Bath", position: 1, images: [] },
                ],
              },
            ],
          });
        }
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );
    renderPage();
    expect(await screen.findByText("0 categories")).toBeTruthy();
    expect(screen.getByText("2 categories")).toBeTruthy();
    expect(screen.getByText("+1")).toBeTruthy();
    expect(screen.getByText("Bath")).toBeTruthy();
    fireEvent.click(screen.getAllByRole("button", { name: "Add section" })[0]);
    expect(await screen.findByRole("heading", { name: "Add section" })).toBeTruthy();
    expect((screen.getByLabelText("Position") as HTMLInputElement).value).toBe("5");
    expect(
      screen.getByText("Add a category on a catalog product before creating a section."),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
    await waitFor(() => {
      expect(screen.queryByRole("heading", { name: "Add section" })).toBeNull();
    });

    cleanup();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/app-sections")) {
          return Response.json({ detail: "Sections are down" }, { status: 500 });
        }
        return Response.json({ categories: [] });
      }),
    );
    renderPage();
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toBe("Sections are down");
  });

  it("saves a new section, reports a save problem, and deletes a row", async () => {
    const png = new File(["img"], "row.png", { type: "image/png" });
    let sections = [everyday];
    let failSave = false;
    let failDelete = false;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = requestMethod(input, init);
        if (url.includes("/api/v1/catalog/categories")) {
          return Response.json({ categories: ["Pain", "Skin"] });
        }
        if (url.includes("/api/v1/app-sections") && (method === "POST" || method === "PUT")) {
          if (failSave) return Response.json({ detail: "Too big" }, { status: 400 });
          return Response.json({ section: everyday });
        }
        if (url.includes("/api/v1/app-sections") && method === "DELETE") {
          if (failDelete) return Response.json({ detail: "Busy" }, { status: 409 });
          sections = [];
          return new Response(null, { status: 204 });
        }
        if (url.includes("/api/v1/app-sections")) return Response.json({ sections });
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );
    renderPage();
    expect(await screen.findByText("Everyday care")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit" }));
    fireEvent.change(await screen.findByLabelText("Name"), { target: { value: "Evening care" } });
    failSave = true;
    fireEvent.click(screen.getByRole("button", { name: "Save section" }));
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toBe("Too big");
    failSave = false;
    fireEvent.click(screen.getByRole("button", { name: "Save section" }));
    await waitFor(() => {
      expect(screen.queryByRole("heading", { name: "Edit section" })).toBeNull();
    });

    fireEvent.click(screen.getByRole("button", { name: "Add section" }));
    expect(await screen.findByRole("heading", { name: "Add section" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Name"), { target: { value: "Night care" } });
    fireEvent.change(screen.getByLabelText("Banner"), { target: { files: [png] } });
    fireEvent.change(screen.getByLabelText("Image"), { target: { files: [png] } });
    fireEvent.change(screen.getByLabelText("Category"), { target: { value: "Skin" } });
    fireEvent.change(screen.getByLabelText("Images"), { target: { files: [png] } });
    fireEvent.submit(document.querySelector("dialog form")!);
    await waitFor(() => {
      expect(screen.queryByRole("heading", { name: "Add section" })).toBeNull();
    });

    fireEvent.click(screen.getByRole("button", { name: "Delete" }));
    const dialog = await screen.findByRole("dialog", { name: "Delete Everyday care?" });
    fireEvent.click(document.querySelector("[data-slot=modal-overlay]")!);
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "Delete" }));
    fireEvent.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Keep" }),
    );
    fireEvent.click(screen.getByRole("button", { name: "Delete" }));
    failDelete = true;
    fireEvent.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Delete" }),
    );
    expect(await screen.findByText("Busy")).toBeTruthy();
    failDelete = false;
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Delete" }));
    await waitFor(() => {
      expect(screen.queryByText("Everyday care")).toBeNull();
    });
    expect(dialog).toBeTruthy();
  });

  it("shows the empty state", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/catalog/categories"))
          return Response.json({ categories: ["Pain"] });
        if (url.includes("/api/v1/app-sections")) return Response.json({ sections: [] });
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );
    renderPage();
    expect(await screen.findByText("No sections yet")).toBeTruthy();
  });

  it("reports a save and delete failure when the payload is not text", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/catalog/categories"))
          return Response.json({ categories: ["Pain"] });
        if (url.includes("/api/v1/app-sections")) return Response.json({ sections: [everyday] });
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );
    const store = createAppStore();
    const dispatch = store.dispatch.bind(store);
    store.dispatch = ((action: unknown) => {
      const result = dispatch(action as never) as Promise<{ type?: string; error?: unknown }>;
      if (result && typeof result.then === "function") {
        return result.then((done) => {
          if (
            done?.type?.includes("appSections/save") ||
            done?.type?.includes("appSections/delete")
          ) {
            return {
              ...done,
              payload: { nope: true },
              error: done.error ?? { message: "Rejected" },
            };
          }
          return done;
        });
      }
      return result;
    }) as typeof store.dispatch;
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    render(
      <Provider store={store}>
        <AppSectionsPage />
      </Provider>,
    );
    expect(await screen.findByText("Everyday care")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit" }));
    fireEvent.click(await screen.findByRole("button", { name: "Save section" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Could not save this section");
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
    fireEvent.click(screen.getByRole("button", { name: "Delete" }));
    fireEvent.click(
      within(await screen.findByRole("dialog")).getByRole("button", { name: "Delete" }),
    );
    expect(await screen.findByText("Could not delete this section")).toBeTruthy();
  });
});
