import { afterEach, describe, expect, it, vi } from "vitest";
import { createAppStore } from "@/store";
import type { AsyncState } from "@/libs/types/asyncState";
import { fetchProduct, saveProduct } from "@/store/slices/catalog";
import { fetchCoupon, saveCoupon } from "@/store/slices/coupons";
import { fetchLead, markLead } from "@/store/slices/leads";
import { decideMedicineRequest, fetchMedicineRequest } from "@/store/slices/medicineRequests";
import { decideOrderPrescription, fetchOrderPrescription } from "@/store/slices/orderPrescriptions";
import { fetchOrder, runOrderAction } from "@/store/slices/orders";
import { blockOwner, fetchOwner } from "@/store/slices/pharmacies";
import { decidePrescription, fetchPrescription } from "@/store/slices/prescriptions";
import { fetchPrep, renamePrep, savePrepLines } from "@/store/slices/prep";
import { decideApplication, fetchApplication } from "@/store/slices/reviews";
import { decideApproval, fetchApproval } from "@/store/slices/approvals";
import { decideBankChange, fetchRider, reviewRider } from "@/store/slices/riders";
import { claimCase, fetchCase, resolveCase, sendCaseMessage } from "@/store/slices/support";
import { actOnPerson, fetchPerson } from "@/store/slices/users";

type Answers = { fulfilled: (...args: never[]) => { type: string } };

const byId = (id: string, status: string) => ({ id, status });
const byPharmacy = (id: string, status: string) => ({ pharmacyId: id, status });
const lead = (id: string, status: string) => ({ lead: { id, status } });

// One shared fault: a saved decision about record A stood on the page of record B.
describe.each([
  ["support", "claim", fetchCase, claimCase, byId],
  ["support", "resolve", fetchCase, resolveCase, byId],
  ["pharmacies", "block", fetchOwner, blockOwner, byPharmacy],
  ["prescriptions", "decide", fetchPrescription, decidePrescription, byId],
  ["orderPrescriptions", "decide", fetchOrderPrescription, decideOrderPrescription, byId],
  ["medicineRequests", "decide", fetchMedicineRequest, decideMedicineRequest, byId],
  ["leads", "mark", fetchLead, markLead, lead],
] as const)("%s, late answer to %s", (slice, _action, load, act, record) => {
  const answer = (thunk: unknown, data: unknown, arg: string) =>
    (thunk as Answers).fulfilled(
      ...([data, "request", arg, { loadedAt: 1 }] as unknown as never[]),
    ) as never;

  function open(id: string) {
    const store = createAppStore();
    store.dispatch(load.pending("request", id));
    store.dispatch(answer(load, record(id, "waiting"), id));
    const detail = () => (store.getState()[slice] as { detail: AsyncState<unknown> }).detail.data;
    return { store, detail };
  }

  it("changes the record that is open, and no other", () => {
    const { store, detail } = open("b");
    store.dispatch(answer(act, record("a", "done"), "a"));
    expect(detail()).toEqual(record("b", "waiting"));
    store.dispatch(answer(act, record("b", "done"), "b"));
    expect(detail()).toEqual(record("b", "done"));
  });

  // A, B, A, then the answer about A, then B: the slot still holds B while it asks for A.
  it("never puts a record under the key of another one", () => {
    const { store, detail } = open("b");
    store.dispatch(load.pending("again", "a"));
    store.dispatch(answer(act, record("a", "done"), "a"));
    expect(detail()).toEqual(record("b", "waiting"));
  });
});

afterEach(() => vi.unstubAllGlobals());

// These answer without the record, so they load it again.
describe.each([
  ["support", "detail", "send", fetchCase, () => sendCaseMessage({ id: "a", text: "Hello" })],
  [
    "orders",
    "detail",
    "cancel",
    fetchOrder,
    () => runOrderAction({ id: "a", action: "cancel", reason: { reasonCode: "fraud", note: "" } }),
  ],
  [
    "riders",
    "detail",
    "review",
    fetchRider,
    () => reviewRider({ accountId: "a", body: { decision: "approve" } }),
  ],
  [
    "riders",
    "detail",
    "bank change",
    fetchRider,
    () =>
      decideBankChange({ accountId: "a", changeId: "c", decision: "confirm", reason: "Called" }),
  ],
  [
    "approvals",
    "detail",
    "approve",
    fetchApproval,
    () => decideApproval({ id: "a", decision: "approve", reason: "" }),
  ],
  [
    "reviews",
    "detail",
    "decide",
    fetchApplication,
    () =>
      decideApplication({ id: "a", route: "compliance-decision", body: { decision: "approve" } }),
  ],
  [
    "users",
    "person",
    "act",
    fetchPerson,
    () => actOnPerson({ id: "a", step: { kind: "enable", reason: "Back" } }),
  ],
  ["prep", "sheet", "rename", fetchPrep, () => renamePrep({ id: "a", name: "New" })],
  ["prep", "sheet", "save", fetchPrep, () => savePrepLines({ id: "a", lines: [] })],
  [
    "catalog",
    "product",
    "save",
    fetchProduct,
    () => saveProduct({ kind: "drug", productId: "a", body: {} }),
  ],
  ["coupons", "detail", "save", fetchCoupon, () => saveCoupon({ id: "a", body: new FormData() })],
] as const)("%s %s, reload after a late answer to %s", (slice, slot, _action, load, act) => {
  function start() {
    // Made before the request starts, so that an early answer is not lost.
    let answer!: () => void;
    const answered = new Promise<void>((resolve) => (answer = resolve));
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        if ((input as Request).method !== "GET") {
          await answered;
        }
        return Response.json({});
      }),
    );
    const store = createAppStore();
    const state = () =>
      (store.getState()[slice] as unknown as Record<string, AsyncState<unknown>>)[slot]!;
    // The table mixes thunks, so their types do not fit one call of dispatch.
    const send = (action: unknown) =>
      store.dispatch(action as never) as unknown as Promise<{ meta: object }>;
    return { send, state, answer };
  }

  it("leaves the record alone that is open by then", async () => {
    const { send, state, answer } = start();
    await send(load("a"));
    const done = send(act());
    await send(load("b"));
    const before = state();
    answer();
    expect((await done).meta).toHaveProperty("requestStatus", "fulfilled");
    expect(before).toMatchObject({ status: "succeeded", key: '"b"' });
    expect(state()).toBe(before);
  });

  it("loads the record again while it is open", async () => {
    const { send, state, answer } = start();
    await send(load("a"));
    const before = state();
    const done = send(act());
    await send(fetchLead("other"));
    answer();
    await done;
    expect(state()).toMatchObject({ status: "succeeded", key: '"a"' });
    expect(state().requestId).not.toBe(before.requestId);
  });
});
