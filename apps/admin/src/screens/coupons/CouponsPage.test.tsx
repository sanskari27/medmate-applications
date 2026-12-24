import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Provider } from "react-redux";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import { SESSION_STORAGE_KEY } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { couponsService } from "@/services/coupons";
import { CouponsPage } from "./CouponsPage";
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
    rights: rightsOf("admin"),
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

function page() {
  return (
    <Provider store={createAppStore()}>
      <MemoryRouter>
        <CouponsPage />
      </MemoryRouter>
    </Provider>
  );
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe("CouponsPage", () => {
  // 01 AC-1
  it("shows no change buttons to a role that only reads", async () => {
    signInAs("support");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        Response.json({ coupons: [{ ...coupon, pharmacyCount: 0 }], page: 1, size: 25, total: 1 }),
      ),
    );
    render(page());
    expect(await screen.findByText("Ten percent off")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Add coupon" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Edit Ten percent off" })).toBeNull();
  });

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

    render(page());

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
    const view = render(page());
    expect(await screen.findByRole("alert")).toBeTruthy();
    view.unmount();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => Response.json({})),
    );
    render(page());
    expect(await screen.findByText("No coupons yet")).toBeTruthy();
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
    render(page());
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

  it("asks before a live coupon is switched off, and keeps the reason of a failure", async () => {
    signInAs("admin");
    let puts = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = requestUrl(input);
        if ((input instanceof Request ? input.method : init?.method) === "PUT") {
          puts += 1;
          if (puts === 1) return Response.json({ detail: "Try later" }, { status: 500 });
          return Response.json({ coupon });
        }
        if (url.includes("/api/v1/coupons/coupon-1")) return Response.json({ coupon });
        return Response.json({
          coupons: [{ ...coupon, pharmacyCount: 0 }],
          page: 1,
          size: 25,
          total: 1,
        });
      }),
    );
    render(page());
    fireEvent.click(await screen.findByRole("button", { name: "Edit Ten percent off" }));
    fireEvent.click(await screen.findByRole("switch", { name: "Active" }));
    fireEvent.click(screen.getByRole("button", { name: "Save coupon" }));
    expect(await screen.findByRole("heading", { name: "Switch off SAVE10?" })).toBeTruthy();
    expect(puts).toBe(0);
    fireEvent.click(await screen.findByRole("button", { name: "Go back" }));
    expect(screen.queryByRole("heading", { name: "Switch off SAVE10?" })).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "Save coupon" }));
    fireEvent.click(await screen.findByRole("button", { name: "Switch off coupon" }));
    expect(await screen.findByText("Try later")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Switch off coupon" }));
    await waitFor(() => {
      expect(screen.queryByRole("heading", { name: "Edit coupon" })).toBeNull();
    });
    expect(screen.getByText("The coupon is saved.")).toBeTruthy();
  });

  it("opens a coupon again with the values of the server, never with the stored ones", async () => {
    signInAs("admin");
    let now = coupon;
    let answer: (() => void) | null = null;
    const save = vi.spyOn(couponsService, "save").mockResolvedValue({ coupon: coupon as never });
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if (requestUrl(input).includes("/api/v1/coupons/coupon-1") && now !== coupon) {
          await new Promise<void>((resolve) => (answer = resolve));
        } else if (!requestUrl(input).includes("/api/v1/coupons/coupon-1")) {
          return Response.json({ coupons: [{ ...coupon, pharmacyCount: 0 }], total: 1 });
        }
        return Response.json({ coupon: now });
      }),
    );
    render(page());
    const edit = await screen.findByRole("button", { name: "Edit Ten percent off" });
    fireEvent.click(edit);
    expect(await screen.findByLabelText("Title")).toHaveProperty("value", "Ten percent off");
    fireEvent.click(screen.getByRole("button", { name: "Cancel" }));

    // A colleague changes the title and pauses the coupon.
    now = { ...coupon, title: "Paused offer", active: false };
    fireEvent.click(edit);
    await waitFor(() => expect(answer).not.toBeNull());
    expect(screen.getByText("Loading coupon")).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "Edit coupon" })).toBeNull();
    answer!();
    expect(await screen.findByLabelText("Title")).toHaveProperty("value", "Paused offer");
    const active = screen.getByRole("switch", { name: "Active" });
    expect(active.getAttribute("aria-checked")).toBe("false");
    fireEvent.click(screen.getByRole("button", { name: "Save coupon" }));
    const body = save.mock.calls[0]![0].get("coupon") as File;
    save.mockRestore();
    const text = await new Promise<string>((resolve) => {
      const reader = new FileReader();
      reader.onload = () => resolve(reader.result as string);
      reader.readAsText(body);
    });
    expect(JSON.parse(text)).toMatchObject({ title: "Paused offer", active: false });
  });

  it("loads a coupon again when Edit is pressed after a failure", async () => {
    signInAs("admin");
    let down = true;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if (!requestUrl(input).includes("/coupon-1")) {
          return Response.json({ coupons: [{ ...coupon, pharmacyCount: 0 }], total: 1 });
        }
        return down
          ? Response.json({ detail: "Not now" }, { status: 500 })
          : Response.json({ coupon });
      }),
    );
    render(page());
    const edit = await screen.findByRole("button", { name: "Edit Ten percent off" });
    fireEvent.click(edit);
    expect(await screen.findByText("Not now")).toBeTruthy();
    down = false;
    fireEvent.click(edit);
    expect(await screen.findByRole("heading", { name: "Edit coupon" })).toBeTruthy();
  });
});
