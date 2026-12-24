import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { json, openPage, serve } from "../../../../test-page";
import { RecordPage } from "./RecordPage";

afterEach(cleanup);

const base = { title: "Order A", back: { to: "/orders", label: "Orders" } };
const tabs = [
  { id: "overview", label: "Overview", content: <p>Items</p> },
  { id: "money", label: "Money", content: <p>Amounts</p> },
];

describe("RecordPage", () => {
  it("opens the tab of the address and renders only that one", () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter initialEntries={["/orders/a?tab=money"]}>
          <RecordPage {...base} tabs={tabs} aside={<p>Side</p>} />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("Amounts")).toBeTruthy();
    expect(screen.queryByText("Items")).toBeNull();
    expect(screen.getByRole("link", { name: "Money" }).getAttribute("aria-current")).toBe("page");
    fireEvent.click(screen.getByRole("link", { name: "Overview" }));
    expect(screen.getByText("Items")).toBeTruthy();
    expect(within(screen.getByRole("complementary")).getByText("Side")).toBeTruthy();
  });

  // 04 rule 7
  it("keeps a destructive button apart from the usual next step", () => {
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <RecordPage
            {...base}
            warnings={<p>Paused</p>}
            actions={<button type="button">New code</button>}
            danger={<button type="button">Cancel order</button>}
          />
        </MemoryRouter>
      </Provider>,
    );
    const group = within(screen.getByRole("group", { name: "Actions" }));
    expect(group.getByRole("button", { name: "New code" }).parentElement).not.toBe(
      group.getByRole("button", { name: "Cancel order" }).parentElement,
    );
    expect(screen.queryByRole("navigation")).toBeNull();
    cleanup();
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <RecordPage {...base} danger={<button type="button">Reject</button>}>
            Body
          </RecordPage>
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByRole("button", { name: "Reject" })).toBeTruthy();
    expect(screen.queryByRole("group", { name: "Actions" })).toBeNull();
  });

  it("adds the history for a role that reads the audit log, and no tabs for one tab", async () => {
    const page = (
      <RecordPage {...base} history={{ type: "order", id: "a" }} tabs={tabs.slice(0, 1)} />
    );
    serve(() => json({ rows: [], page: 1, size: 25, total: 0 }));
    openPage("/orders/a?tab=history", { "/orders/a": page }, "support");
    expect(screen.getByText("Items")).toBeTruthy();
    expect(screen.queryByRole("navigation")).toBeNull();
    cleanup();
    openPage("/orders/a?tab=history", { "/orders/a": page }, "compliance");
    expect(screen.getByRole("link", { name: "History" }).getAttribute("aria-current")).toBe("page");
    expect(await screen.findByText("No changes in this period")).toBeTruthy();
    vi.unstubAllGlobals();
  });
});
