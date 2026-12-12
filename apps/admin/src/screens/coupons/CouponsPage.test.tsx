import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { CouponsPage } from "./CouponsPage";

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

const coupon = {
  id: "coupon-1",
  code: "SAVE10",
  title: "Ten percent off",
  discountType: "pct",
  discountValue: "10.00",
  maxDiscount: null,
  minOrder: null,
  startsAt: null,
  endsAt: null,
  maxRedemptions: null,
  maxPerCustomer: null,
  pharmacyScope: "all",
  pharmacyIds: [],
  active: true,
  redemptions: 0,
  banner: { contentType: "image/png", url: "http://127.0.0.1/banner.png" },
  createdAt: "2026-11-27T00:00:00Z",
  updatedAt: "2026-11-27T00:00:00Z",
};

function requestUrl(input: RequestInfo | URL) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  return input.url;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("CouponsPage", () => {
  it("closes the editor after a coupon is saved", async () => {
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        if (url.includes("/api/v1/coupons/coupon-1") && init?.method === "PUT") {
          return Response.json({ coupon });
        }
        if (url.includes("/api/v1/coupons/coupon-1")) return Response.json({ coupon });
        if (url.includes("/api/v1/coupons")) {
          return Response.json({
            coupons: [{ ...coupon, pharmacyCount: 0 }],
            page: 1,
            size: 25,
            total: 1,
          });
        }
        return Response.json({ detail: "Not found" }, { status: 404 });
      }),
    );

    render(
      <Provider store={createAppStore()}>
        <CouponsPage />
      </Provider>,
    );

    fireEvent.click(await screen.findByRole("button", { name: "Edit Ten percent off" }));
    fireEvent.click(await screen.findByRole("button", { name: "Save coupon" }));

    await waitFor(() => {
      expect(screen.queryByRole("heading", { name: "Edit coupon" })).toBeNull();
    });
    expect(screen.getByText("Ten percent off")).toBeTruthy();
  });

  it("shows a failed list and an empty list", async () => {
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => Response.json({ detail: "no" }, { status: 500 })),
    );
    const view = render(
      <Provider store={createAppStore()}>
        <CouponsPage />
      </Provider>,
    );
    expect(await screen.findByRole("alert")).toBeTruthy();
    view.unmount();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => Response.json({})),
    );
    render(
      <Provider store={createAppStore()}>
        <CouponsPage />
      </Provider>,
    );
    expect(await screen.findByText("No coupons yet.")).toBeTruthy();
  });

  it("shows a paused coupon, a failed detail, and the add dialog", async () => {
    sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ session, pinReset: false }));
    let reads = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = requestUrl(input);
        const method = input instanceof Request ? input.method : "GET";
        if (url.includes("/api/v1/coupons/coupon-1")) {
          reads += 1;
          if (reads === 1) {
            return Response.json({ detail: "Could not load this coupon" }, { status: 500 });
          }
          return Response.json({ coupon: null });
        }
        if (method === "POST") {
          return Response.json({ detail: "Could not save this coupon" }, { status: 500 });
        }
        return Response.json({
          coupons: [
            {
              ...coupon,
              pharmacyScope: "selected",
              pharmacyCount: 2,
              active: false,
              maxRedemptions: null,
            },
          ],
        });
      }),
    );
    render(
      <Provider store={createAppStore()}>
        <CouponsPage />
      </Provider>,
    );
    expect(await screen.findByText(/Paused/)).toBeTruthy();
    expect(screen.getByText(/2 pharmacies/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Edit Ten percent off" }));
    expect(await screen.findByText("Could not load this coupon")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Add coupon" }));
    expect(
      await screen.findByRole("heading", { name: "Add coupon", hidden: true } as never),
    ).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Code", { hidden: true } as never), {
      target: { value: "SAVE10" },
    });
    fireEvent.change(screen.getByLabelText("Title", { hidden: true } as never), {
      target: { value: "Ten percent off" },
    });
    fireEvent.change(screen.getByLabelText("Discount", { hidden: true } as never), {
      target: { value: "10" },
    });
    const banner = new File(["img"], "banner.png", { type: "image/png" });
    fireEvent.change(screen.getByLabelText("Banner", { hidden: true } as never), {
      target: { files: [banner] },
    });
    fireEvent.submit(document.querySelector("form")!);
    expect(await screen.findByText("Could not save this coupon")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Cancel", hidden: true } as never));
    await waitFor(() => {
      expect(
        screen.queryByRole("heading", { name: "Add coupon", hidden: true } as never),
      ).toBeNull();
    });
    fireEvent.click(screen.getByRole("button", { name: "Edit Ten percent off" }));
    expect(
      await screen.findByRole("heading", { name: "Add coupon", hidden: true } as never),
    ).toBeTruthy();
  });
});
