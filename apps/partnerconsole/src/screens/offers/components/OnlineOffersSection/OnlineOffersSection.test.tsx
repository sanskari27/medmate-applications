import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import type { OfferAccess } from "@/libs/utils/offersUtils/model";
import type { OnlineOffer } from "@/libs/utils/offersUtils/online";
import { OnlineOffersSection } from "./OnlineOffersSection";

const active: OnlineOffer = {
  id: "coupon-1",
  code: "STORE10",
  title: "Store welcome",
  discountType: "pct",
  discountValue: "10.00",
  maxDiscount: "40.00",
  minOrder: null,
  startsAt: "2026-01-01T04:30:00.000Z",
  endsAt: null,
  maxRedemptions: null,
  maxPerCustomer: 1,
  active: true,
  redemptions: 2,
  banner: { contentType: "image/png", url: "https://files.example/a.png" },
};

const paused: OnlineOffer = {
  ...active,
  id: "coupon-2",
  code: "FLAT50",
  title: "Flat pause",
  discountType: "flat",
  discountValue: "50.00",
  maxDiscount: null,
  startsAt: null,
  endsAt: "2026-03-01T04:30:00.000Z",
  maxRedemptions: 5,
  active: false,
  redemptions: 1,
  banner: { contentType: "image/png", url: "https://files.example/b.png" },
};

const access: OfferAccess = { create: true, update: true, delete: false };

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function renderSection(handler: (url: string, method: string) => Response | Promise<Response>) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input instanceof Request ? input.url : input);
      const method = init?.method ?? (input instanceof Request ? input.method : "GET");
      return handler(url, method);
    }),
  );
  return render(
    <Provider store={createAppStore()}>
      <OnlineOffersSection access={access} />
    </Provider>,
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("OnlineOffersSection", () => {
  it("filters coupons, toggles one, and saves a create and an edit", async () => {
    const calls: string[] = [];
    renderSection((url, method) => {
      calls.push(`${method} ${url}`);
      if (method === "GET") return json({ coupons: [active, paused] });
      if (method === "POST" || method === "PUT") {
        if (url.endsWith("fail")) return json({ detail: "nope" }, 400);
        return json({ coupon: active });
      }
      return json({ coupons: [active, paused] });
    });
    expect(await screen.findByText("STORE10")).toBeTruthy();
    expect(screen.getByText("10% up to ₹40")).toBeTruthy();
    expect(screen.getByText("₹50 OFF")).toBeTruthy();
    expect(screen.getAllByText("Paused").length).toBeGreaterThan(0);
    expect(screen.getByText(/2 uses/)).toBeTruthy();
    expect(screen.getByText(/1 \/ 5 uses/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Search online offers"), { target: { value: "zzz" } });
    expect(screen.getByText("No online offers match this filter.")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Online offer status"), { target: { value: "paused" } });
    fireEvent.change(screen.getByLabelText("Search online offers"), { target: { value: "flat" } });
    expect(screen.getByText("FLAT50")).toBeTruthy();
    expect(screen.queryByText("STORE10")).toBeNull();
    fireEvent.change(screen.getByLabelText("Online offer status"), { target: { value: "active" } });
    fireEvent.change(screen.getByLabelText("Search online offers"), { target: { value: "" } });
    expect(screen.getByText("STORE10")).toBeTruthy();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
        const method = init?.method ?? "GET";
        if (method === "PUT") return json({ detail: "toggle nope" }, 400);
        return json({ coupons: [active, paused] });
      }),
    );
    fireEvent.click(screen.getByRole("switch", { name: "Toggle Store welcome" }));
    expect(await screen.findByText("toggle nope")).toBeTruthy();

    vi.stubGlobal(
      "fetch",
      vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
        const method = init?.method ?? "GET";
        if (method === "PUT") return json({ coupon: { ...active, active: false } });
        return json({ coupons: [active, paused] });
      }),
    );
    fireEvent.click(screen.getByRole("switch", { name: "Toggle Store welcome" }));
    await waitFor(() => expect(screen.queryByText("toggle nope")).toBeNull());

    fireEvent.click(screen.getByRole("button", { name: "Create coupon" }));
    expect(screen.getByRole("dialog", { name: "Create coupon" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Close" }));

    fireEvent.click(screen.getByRole("button", { name: "Edit" }));
    fireEvent.change(screen.getByLabelText("Title"), { target: { value: "Edited welcome" } });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
        const method = init?.method ?? "GET";
        if (method === "PUT") return json({ detail: "save nope" }, 400);
        return json({ coupons: [active] });
      }),
    );
    fireEvent.click(screen.getByRole("button", { name: "Save coupon" }));
    expect(await screen.findByText("save nope")).toBeTruthy();

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ coupons: [active] })),
    );
    fireEvent.click(screen.getByRole("button", { name: "Save coupon" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());

    fireEvent.click(screen.getByRole("button", { name: "Create coupon" }));
    fireEvent.change(screen.getByLabelText("Coupon code"), { target: { value: "NEW10" } });
    fireEvent.change(screen.getByLabelText("Title"), { target: { value: "New" } });
    fireEvent.change(document.getElementById("online-banner") as HTMLInputElement, {
      target: { files: [new File(["a"], "a.png", { type: "image/png" })] },
    });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
        const method = init?.method ?? "GET";
        if (method === "POST") return json({ coupon: active });
        return json({ coupons: [active] });
      }),
    );
    fireEvent.click(screen.getAllByRole("button", { name: "Create coupon" }).at(-1) as HTMLElement);
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(calls.some((call) => call.startsWith("GET"))).toBe(true);
  });

  it("shows loading, an empty list, a load error, and hides actions without keys", async () => {
    let release: (response: Response) => void = () => undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(
        () =>
          new Promise<Response>((resolve) => {
            release = resolve;
          }),
      ),
    );
    const view = render(
      <Provider store={createAppStore()}>
        <OnlineOffersSection access={{ create: false, update: false, delete: false }} />
      </Provider>,
    );
    expect(screen.getByText("Loading online offers")).toBeTruthy();
    release(json({ detail: "down" }, 500));
    expect(await screen.findByText("down")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Create coupon" })).toBeNull();

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ coupons: [active] })),
    );
    view.rerender(
      <Provider store={createAppStore()}>
        <OnlineOffersSection access={{ create: false, update: false, delete: false }} />
      </Provider>,
    );
    expect(await screen.findByText("STORE10")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Edit" })).toBeNull();
    expect(screen.queryByRole("switch", { name: "Toggle Store welcome" })).toBeNull();

    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ coupons: [] })),
    );
    view.rerender(
      <Provider store={createAppStore()}>
        <OnlineOffersSection access={access} />
      </Provider>,
    );
    expect(await screen.findByText("No online offers yet")).toBeTruthy();
  });
});
