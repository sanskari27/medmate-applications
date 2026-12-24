import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { orderPrescriptionsService } from "@/services/orderPrescriptions";
import { orderPrescriptionsReducer } from "./orderPrescriptionsSlice";
import {
  selectOrderPrescription,
  selectOrderPrescriptionDecision,
  selectOrderPrescriptions,
} from "./orderPrescriptionsSelectors";
import {
  decideOrderPrescription,
  fetchOrderPrescription,
  fetchOrderPrescriptions,
  readOrderPrescriptionFile,
} from "./orderPrescriptionsThunks";

vi.mock("@/services/orderPrescriptions", () => ({
  orderPrescriptionsService: { list: vi.fn(), detail: vi.fn(), decide: vi.fn(), readFile: vi.fn() },
}));

describe("orderPrescriptions slice", () => {
  it("stores the list after a successful load", async () => {
    vi.mocked(orderPrescriptionsService.list).mockResolvedValue({
      orders: [],
      page: 1,
      size: 25,
      total: 0,
    });
    const store = configureStore({ reducer: { orderPrescriptions: orderPrescriptionsReducer } });
    await store.dispatch(fetchOrderPrescriptions({ page: 1, size: 25, status: "pending" }));
    expect(store.getState().orderPrescriptions.list.status).toBe("succeeded");
  });

  it("stores the problem detail when the load fails", async () => {
    vi.mocked(orderPrescriptionsService.list).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { orderPrescriptions: orderPrescriptionsReducer } });
    await store.dispatch(fetchOrderPrescriptions({ page: 1, size: 25, status: "pending" }));
    expect(store.getState().orderPrescriptions.list).toMatchObject({
      status: "failed",
      error: "Not available",
    });
  });

  it("stores a decision and reads the file", async () => {
    vi.mocked(orderPrescriptionsService.list).mockResolvedValue({
      orders: [{ id: "a" }, { id: "b" }],
    } as never);
    vi.mocked(orderPrescriptionsService.decide).mockResolvedValue({
      id: "a",
      status: "ok",
    } as never);
    vi.mocked(orderPrescriptionsService.readFile).mockResolvedValue(new Blob(["a"]));
    const store = configureStore({
      reducer: { orderPrescriptions: orderPrescriptionsReducer },
    });
    vi.mocked(orderPrescriptionsService.detail).mockResolvedValue({ id: "a" } as never);
    await store.dispatch(fetchOrderPrescription("a"));
    await store.dispatch(fetchOrderPrescriptions({ page: 1, size: 25, status: "pending" }));
    await store.dispatch(
      decideOrderPrescription({ id: "a", body: { decision: "approve", prescribedBy: "Dr Rao" } }),
    );
    expect(store.getState().orderPrescriptions.detail.data).toEqual({ id: "a", status: "ok" });
    await expect(
      store.dispatch(readOrderPrescriptionFile({ id: "a", page: 0 })).unwrap(),
    ).resolves.toBeInstanceOf(Blob);
    vi.mocked(orderPrescriptionsService.decide).mockRejectedValue(new Error("down"));
    await store.dispatch(
      decideOrderPrescription({ id: "a", body: { decision: "approve", prescribedBy: "Dr Rao" } }),
    );
    expect(store.getState().orderPrescriptions.decide.error).toBe(
      "Could not verify this prescription",
    );
    await store.dispatch(
      decideOrderPrescription({ id: "a", body: { decision: "reject", reason: "no" } }),
    );
    expect(store.getState().orderPrescriptions.decide.error).toBe(
      "Could not reject this prescription",
    );
  });

  it("loads one order and selects each part", async () => {
    vi.mocked(orderPrescriptionsService.detail).mockResolvedValue({ id: "a" } as never);
    const store = configureStore({ reducer: { orderPrescriptions: orderPrescriptionsReducer } });
    await store.dispatch(fetchOrderPrescription("a"));
    expect(selectOrderPrescription(store.getState()).data).toEqual({ id: "a" });
    expect(selectOrderPrescriptions(store.getState()).status).toBe("idle");
    expect(selectOrderPrescriptionDecision(store.getState()).status).toBe("idle");
  });
});
