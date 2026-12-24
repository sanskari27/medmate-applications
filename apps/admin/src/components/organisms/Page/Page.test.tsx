import { act, cleanup, render, screen } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import { afterEach, describe, expect, it } from "vitest";
import { Page } from "./Page";

afterEach(cleanup);

function show(state?: unknown, props: Partial<Parameters<typeof Page>[0]> = {}) {
  const router = createMemoryRouter(
    [
      {
        path: "/orders/a",
        element: (
          <Page title="Order A" back={{ to: "/orders", label: "Orders" }} {...props}>
            Body
          </Page>
        ),
      },
    ],
    { initialEntries: [{ pathname: "/orders/a", state }] },
  );
  render(<RouterProvider router={router} />);
  return router;
}

describe("Page", () => {
  it("names the page and the browser tab", () => {
    show(undefined, { sub: "Placed today", actions: <button type="button">Go</button> });
    expect(screen.getByRole("heading", { level: 1, name: "Order A" })).toBeTruthy();
    expect(document.title).toBe("Order A · MedMate admin");
    expect(screen.getByRole("link", { name: "Orders" }).getAttribute("href")).toBe("/orders");
  });

  // 04 AC-5: the same filters and the same page after going back.
  it("goes back to the list with the filters that the person came with", () => {
    show({ from: "/orders?q=ria&page=2" });
    expect(screen.getByRole("link", { name: "Orders" }).getAttribute("href")).toBe(
      "/orders?q=ria&page=2",
    );
    cleanup();
    show({ from: "/riders/r" });
    expect(screen.getByRole("link", { name: "Orders" }).getAttribute("href")).toBe("/orders");
  });

  it("shows the result of the page before it once", async () => {
    const router = show({ from: "/orders?page=2", notice: "Approved." });
    expect(screen.getByRole("status").textContent).toBe("Approved.");
    await act(async () => {});
    expect(router.state.location.state).toEqual({ from: "/orders?page=2" });
    expect(screen.getByRole("status").textContent).toBe("Approved.");
  });

  it("shows its own result and failure instead", () => {
    show({ notice: "Approved." }, { notice: "Saved." });
    expect(screen.getByRole("status").textContent).toBe("Saved.");
    cleanup();
    show({ notice: "Approved." }, { error: "Could not save", back: undefined });
    expect(screen.getByRole("alert").textContent).toBe("Could not save");
    // The region stays, because a reader can miss one that arrives together with its text.
    expect(screen.getByRole("status").textContent).toBe("");
    expect(screen.queryByRole("link")).toBeNull();
  });
});
