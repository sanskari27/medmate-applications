import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { ordersService } from "@/services/orders";
import { ordersReducer } from "./ordersSlice";
import { fetchOrders, readOrderPrescriptionFile, readParcelPhoto } from "./ordersThunks";

vi.mock("@/services/orders", () => ({
  ordersService: { listOrders: vi.fn(), readPrescriptionFile: vi.fn(), readParcelPhoto: vi.fn() },
}));
const page = { orders: [], page: 1, size: 25, total: 0, counts: {} };

describe("orders slice", () => {
  it("stores orders after a successful load", async () => {
    vi.mocked(ordersService.listOrders).mockResolvedValue(page);
    const store = configureStore({ reducer: { orders: ordersReducer } });
    await store.dispatch(fetchOrders({ page: 1, size: 25 }));
    expect(store.getState().orders.list).toMatchObject({ status: "succeeded", data: page });
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(ordersService.listOrders).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { orders: ordersReducer } });
    await store.dispatch(fetchOrders({ page: 1, size: 25 }));
    expect(store.getState().orders.list).toMatchObject({
      status: "failed",
      error: "Not available",
    });
  });

  it("reads a prescription file and a parcel photo", async () => {
    vi.mocked(ordersService.readPrescriptionFile).mockResolvedValue(new Blob(["a"]));
    vi.mocked(ordersService.readParcelPhoto).mockResolvedValue(new Blob(["b"]));
    const store = configureStore({ reducer: { orders: ordersReducer } });
    await expect(
      store.dispatch(readOrderPrescriptionFile({ id: "file-1", page: 1 })).unwrap(),
    ).resolves.toBeInstanceOf(Blob);
    expect(ordersService.readPrescriptionFile).toHaveBeenCalledWith("file-1", 1);
    await expect(store.dispatch(readParcelPhoto("photo-1")).unwrap()).resolves.toBeInstanceOf(Blob);
  });
});
