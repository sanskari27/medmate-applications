import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { couponsService } from "@/services/coupons";
import { couponsReducer } from "./couponsSlice";
import { fetchCoupon, fetchCoupons, saveCoupon } from "./couponsThunks";
vi.mock("@/services/coupons", () => ({
  couponsService: { list: vi.fn(), read: vi.fn(), save: vi.fn() },
}));
vi.mock("@/services/pharmacies", () => ({ pharmaciesService: { listOwners: vi.fn() } }));
describe("coupons slice", () => {
  it("stores coupons after a successful load", async () => {
    vi.mocked(couponsService.list).mockResolvedValue({ coupons: [], page: 1, size: 25, total: 0 });
    const store = configureStore({ reducer: { coupons: couponsReducer } });
    await store.dispatch(fetchCoupons({ page: 1, size: 25 }));
    expect(store.getState().coupons.list.status).toBe("succeeded");
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(couponsService.list).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { coupons: couponsReducer } });
    await store.dispatch(fetchCoupons({ page: 1, size: 25 }));
    expect(store.getState().coupons.list.error).toBe("Not available");
  });

  it("saves a coupon with and without a loaded list", async () => {
    vi.mocked(couponsService.list).mockResolvedValue({ coupons: [], page: 1, size: 25, total: 0 });
    vi.mocked(couponsService.read).mockResolvedValue({ coupon: { id: "c1" } as never });
    vi.mocked(couponsService.save).mockResolvedValue({ coupon: { id: "c1" } as never });
    const store = configureStore({ reducer: { coupons: couponsReducer } });
    await store.dispatch(saveCoupon({ body: new FormData() }));
    await store.dispatch(fetchCoupons({ page: 1, size: 25 }));
    await store.dispatch(fetchCoupon("c1"));
    await store.dispatch(saveCoupon({ id: "c1", body: new FormData() }));
    expect(couponsService.read).toHaveBeenCalledTimes(2);
    vi.mocked(couponsService.save).mockRejectedValue(new Error("down"));
    await store.dispatch(saveCoupon({ body: new FormData() }));
    expect(store.getState().coupons.save.error).toBe("Could not save this coupon");
  });
});
