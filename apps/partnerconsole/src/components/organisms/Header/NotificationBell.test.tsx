import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Session } from "@/libs/types";
import { writeSession } from "@/services/storage";
import { createAppStore } from "@/store";
import { noticeReceived } from "@/store/slices/notifications";
import { NotificationBell } from "./NotificationBell";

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
    pharmacyRole: "owner",
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

function notice(id: string, type: string, title: string) {
  return {
    id,
    type,
    title,
    body: "Body",
    subjectId: id,
    href: type.startsWith("stock") ? "/inventory?filter=low" : `/online-orders/${id}`,
    createdAt: "2026-06-01T12:00:00Z",
  };
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("NotificationBell", () => {
  it("shows the empty popup and closes it", () => {
    writeSession(session);
    render(
      <Provider store={createAppStore()}>
        <MemoryRouter>
          <NotificationBell />
        </MemoryRouter>
      </Provider>,
    );
    fireEvent.click(screen.getByRole("button", { name: "Notifications" }));
    expect(screen.getByText("No notifications")).toBeTruthy();
    fireEvent.mouseDown(screen.getByRole("dialog", { name: "Notifications" }));
    fireEvent.keyDown(document, { key: "a" });
    fireEvent.keyDown(document, { key: "Escape" });
    expect(screen.queryByText("No notifications")).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Notifications" }));
    fireEvent.mouseDown(document.body);
    expect(screen.queryByRole("dialog", { name: "Notifications" })).toBeNull();
  });

  it("clears one notice, clears all, and opens a cta", async () => {
    writeSession(session);
    vi.stubGlobal(
      "fetch",
      vi.fn(
        async () => new Response(JSON.stringify({ success: true, data: null }), { status: 200 }),
      ),
    );
    const store = createAppStore();
    store.dispatch(noticeReceived(notice("n1", "order_new", "New order")));
    store.dispatch(noticeReceived(notice("n2", "support_reply", "Desk replied")));
    store.dispatch(noticeReceived(notice("n3", "stock_low", "Low stock")));
    store.dispatch(noticeReceived(notice("n4", "other", "Other")));
    render(
      <Provider store={store}>
        <MemoryRouter>
          <NotificationBell />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("4")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Notifications" }));
    fireEvent.click(screen.getByRole("link", { name: "Open order" }));
    fireEvent.click(screen.getByRole("button", { name: "Notifications" }));
    fireEvent.click(screen.getByRole("button", { name: "Clear New order" }));
    fireEvent.click(screen.getByRole("link", { name: "Open ticket" }));
    fireEvent.click(screen.getByRole("button", { name: "Notifications" }));
    fireEvent.click(screen.getByRole("button", { name: "Clear Desk replied" }));
    fireEvent.click(screen.getByRole("link", { name: "Open inventory" }));
    fireEvent.click(screen.getByRole("button", { name: "Notifications" }));
    fireEvent.click(screen.getByRole("button", { name: "Clear all" }));
  });

  it("caps the badge at 99+", () => {
    writeSession(session);
    const store = createAppStore();
    for (let i = 0; i < 100; i += 1) {
      store.dispatch(noticeReceived(notice(`n${i}`, "rider_arrived", `Rider ${i}`)));
    }
    render(
      <Provider store={store}>
        <MemoryRouter>
          <NotificationBell />
        </MemoryRouter>
      </Provider>,
    );
    expect(screen.getByText("99+")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Notifications" }));
    fireEvent.click(screen.getAllByRole("link", { name: "Open order" })[0]!);
  });
});
