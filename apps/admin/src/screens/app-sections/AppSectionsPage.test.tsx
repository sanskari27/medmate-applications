import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { AppSectionsPage } from "./AppSectionsPage";
import { rightsOf, signInAs } from "../../../test-rights";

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
    rights: rightsOf("sales"),
    pinSetupRequired: false,
  },
};

const everyday = {
  id: "section-1",
  title: "Everyday care",
  position: 1,
  published: false,
  categories: [{ name: "Pain", images: ["http://127.0.0.1/pain.png"] }],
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
      <MemoryRouter>
        <AppSectionsPage />
      </MemoryRouter>
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("AppSectionsPage", () => {
  // 01 AC-1
  it("shows no change buttons to a role that only reads", async () => {
    signInAs("support");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => Response.json({ sections: [everyday] })),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <AppSectionsPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText("Everyday care")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Add section" })).toBeNull();
    expect(screen.queryByRole("button", { name: /^Edit/ })).toBeNull();
    cleanup();
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) =>
        requestUrl(input).includes("/staff/role-guide")
          ? Response.json({
              roles: [{ key: "sales", label: "Sales" }],
              rights: [{ key: "catalog:act", area: "Catalogue", roles: ["sales"] }],
            })
          : Response.json({ sections: [] }),
      ),
    );
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <AppSectionsPage />
        </MemoryRouter>
      </Provider>,
    );
    expect(await screen.findByText(/Adding a section is for Sales/)).toBeTruthy();
  });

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
          return Response.json({ sections: [everyday] });
        }
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );

    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <AppSectionsPage />
        </MemoryRouter>
      </Provider>,
    );

    expect(await screen.findByText("Everyday care")).toBeTruthy();
    expect(screen.getByText("Pain")).toBeTruthy();
    expect(screen.getByText(/Position 1/)).toBeTruthy();
    expect(screen.getByText("Not published")).toBeTruthy();
    expect(document.querySelectorAll("section img")).toHaveLength(1);
    expect(document.querySelector("section img")?.getAttribute("src")).toBe(
      "http://127.0.0.1/pain.png",
    );
    fireEvent.click(screen.getByRole("button", { name: "Edit Everyday care" }));
    expect(await screen.findByRole("heading", { name: "Edit section" })).toBeTruthy();
    expect(screen.getByLabelText("Name")).toBeTruthy();
    expect(screen.queryByLabelText("Banner")).toBeNull();
    expect(screen.queryByLabelText("Image")).toBeNull();
    expect((screen.getByLabelText("Category") as HTMLInputElement).value).toBe("Pain");
    expect((screen.getByLabelText("Image URL 1") as HTMLInputElement).value).toBe(
      "http://127.0.0.1/pain.png",
    );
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
                published: true,
                categories: [
                  {
                    name: "Skin",
                    images: [" ", "http://127.0.0.1/skin.png", "http://127.0.0.1/skin-2.png"],
                  },
                  { name: "Bath", images: ["  "] },
                ],
              },
            ],
          });
        }
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );
    renderPage();
    expect(await screen.findByText(/Position 1 · 0 categories/)).toBeTruthy();
    expect(screen.getByText(/Position 4 · 2 categories/)).toBeTruthy();
    expect(screen.getByText("Published")).toBeTruthy();
    expect(screen.getByText("+1")).toBeTruthy();
    expect(screen.getByText("Bath")).toBeTruthy();
    expect(screen.getAllByText("No image, hidden in the app")).toHaveLength(1);
    expect(
      [...document.querySelectorAll("section img")].map((img) => img.getAttribute("src")),
    ).toEqual(["http://127.0.0.1/skin.png"]);
    fireEvent.click(screen.getAllByRole("button", { name: "Add section" })[0]);
    expect(await screen.findByRole("heading", { name: "Add section" })).toBeTruthy();
    expect((screen.getByLabelText("Position") as HTMLInputElement).value).toBe("5");
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(screen.getByRole("alert").textContent).toBe("Categories are down");
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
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
    expect(screen.getByRole("alert").textContent).toContain("Sections are down");
  });

  it("saves a new section and reports a save problem", async () => {
    const sections = [everyday];
    let failSave = false;
    const saved: unknown[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        const method = requestMethod(input, init);
        if (url.includes("/api/v1/catalog/categories")) {
          return Response.json({ categories: ["Pain", "Skin"] });
        }
        if (url.includes("/api/v1/app-sections") && (method === "POST" || method === "PUT")) {
          const request = input instanceof Request ? input : new Request(input, init);
          expect(request.headers.get("content-type")).toBe("application/json");
          saved.push(JSON.parse(await request.text()));
          if (failSave) return Response.json({ detail: "Too big" }, { status: 400 });
          return Response.json({ section: everyday });
        }
        if (url.includes("/api/v1/app-sections")) return Response.json({ sections });
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );
    renderPage();
    expect(await screen.findByText("Everyday care")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit Everyday care" }));
    fireEvent.change(await screen.findByLabelText("Name"), { target: { value: "Evening care" } });
    failSave = true;
    // The form saves only when the categories are there.
    await waitFor(() =>
      expect(screen.getByRole("button", { name: "Save section" })).toHaveProperty(
        "disabled",
        false,
      ),
    );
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
    fireEvent.click(screen.getByLabelText("Published"));
    fireEvent.focus(screen.getByRole("combobox", { name: "Category" }));
    fireEvent.change(screen.getByRole("combobox", { name: "Category" }), {
      target: { value: "Skin" },
    });
    fireEvent.click(await screen.findByRole("option", { name: "Skin" }));
    fireEvent.click(screen.getByRole("button", { name: "Add image URL" }));
    fireEvent.change(screen.getByLabelText("Image URL 1"), {
      target: { value: " http://127.0.0.1/skin.png " },
    });
    fireEvent.submit(document.querySelector("dialog form")!);
    await waitFor(() => {
      expect(screen.queryByRole("heading", { name: "Add section" })).toBeNull();
    });
    expect(saved).toEqual([
      {
        title: "Evening care",
        position: 1,
        published: false,
        categories: [{ name: "Pain", images: ["http://127.0.0.1/pain.png"] }],
      },
      {
        title: "Evening care",
        position: 1,
        published: false,
        categories: [{ name: "Pain", images: ["http://127.0.0.1/pain.png"] }],
      },
      {
        title: "Night care",
        position: 2,
        published: true,
        categories: [{ name: "Skin", images: ["http://127.0.0.1/skin.png"] }],
      },
    ]);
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

  it("reports a save failure that has no detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/catalog/categories"))
          return Response.json({ categories: ["Pain"] });
        if (requestMethod(input, init) === "PUT") return Response.json({}, { status: 500 });
        if (url.includes("/api/v1/app-sections")) return Response.json({ sections: [everyday] });
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );
    renderPage();
    expect(await screen.findByText("Everyday care")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit Everyday care" }));
    await waitFor(() =>
      expect(
        (screen.getByRole("button", { name: "Save section" }) as HTMLButtonElement).disabled,
      ).toBe(false),
    );
    fireEvent.click(screen.getByRole("button", { name: "Save section" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Could not save this section");
  });
});
