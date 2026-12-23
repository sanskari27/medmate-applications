import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { orderPrescriptionsService } from "@/services/orderPrescriptions";
import { orderPrescriptionsReducer } from "./orderPrescriptionsSlice";
import {
  decideOrderPrescription,
  fetchOrderPrescriptions,
  readOrderPrescriptionFile,
} from "./orderPrescriptionsThunks";

vi.mock("@/services/orderPrescriptions", () => ({
  orderPrescriptionsService: { list: vi.fn(), decide: vi.fn(), readFile: vi.fn() },
}));

describe("orderPrescriptions slice", () => {
  it("stores the list after a successful load", async () => {
    vi.mocked(orderPrescriptionsService.list).mockResolvedValue({ orders: [] });
    const store = configureStore({ reducer: { orderPrescriptions: orderPrescriptionsReducer } });
    await store.dispatch(fetchOrderPrescriptions("pending"));
    expect(store.getState().orderPrescriptions.list.status).toBe("succeeded");
  });

  it("stores the problem detail when the load fails", async () => {
    vi.mocked(orderPrescriptionsService.list).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { orderPrescriptions: orderPrescriptionsReducer } });
    await store.dispatch(fetchOrderPrescriptions("pending"));
    expect(store.getState().orderPrescriptions.list).toMatchObject({
      status: "failed",
      error: "Not available",
    });
  });

  it("stores a decision on the open list and reads the file", async () => {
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
    await store.dispatch(
      decideOrderPrescription({ id: "a", body: { decision: "approve", prescribedBy: "Dr Rao" } }),
    );
    await store.dispatch(fetchOrderPrescriptions("pending"));
    await store.dispatch(
      decideOrderPrescription({ id: "a", body: { decision: "approve", prescribedBy: "Dr Rao" } }),
    );
    expect(store.getState().orderPrescriptions.list.data?.orders[0]).toMatchObject({ id: "a" });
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
});
