import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { usersService } from "@/services/users";
import { usersReducer } from "./usersSlice";
import { createStaff, fetchStaff, updateStaff } from "./usersThunks";

vi.mock("@/services/users", () => ({
  usersService: { list: vi.fn(), create: vi.fn(), update: vi.fn() },
}));

describe("users slice", () => {
  it("stores staff after a successful load", async () => {
    vi.mocked(usersService.list).mockResolvedValue([]);
    const store = configureStore({ reducer: { users: usersReducer } });
    await store.dispatch(fetchStaff());
    expect(store.getState().users.list).toMatchObject({ status: "succeeded", data: [] });
  });

  it("stores the problem detail when the load fails", async () => {
    vi.mocked(usersService.list).mockRejectedValue({ detail: "Could not load staff" });
    const store = configureStore({ reducer: { users: usersReducer } });
    await store.dispatch(fetchStaff());
    expect(store.getState().users.list).toMatchObject({
      status: "failed",
      error: "Could not load staff",
    });
  });

  it("inserts and updates staff on an empty or loaded list", async () => {
    const ada = {
      id: "1",
      phone: "1",
      displayName: "Ada",
      subtypes: ["sales" as const],
      disabled: false,
    };
    const bea = { ...ada, id: "2", displayName: "Bea" };
    vi.mocked(usersService.create).mockResolvedValue(ada);
    vi.mocked(usersService.update).mockResolvedValue({ ...ada, displayName: "Ann" });
    const store = configureStore({ reducer: { users: usersReducer } });
    await store.dispatch(createStaff({ phone: "1", displayName: "Ada", subtypes: ["sales"] }));
    expect(store.getState().users.list.data).toEqual([ada]);
    await store.dispatch(updateStaff({ id: "missing", body: { displayName: "Ann" } }));
    vi.mocked(usersService.list).mockResolvedValue([ada, bea]);
    await store.dispatch(fetchStaff());
    await store.dispatch(createStaff({ phone: "1", displayName: "Ada", subtypes: ["sales"] }));
    await store.dispatch(updateStaff({ id: "1", body: { displayName: "Ann" } }));
    expect(store.getState().users.list.data?.map((row) => row.id)).toEqual(["1", "2"]);
    const fresh = configureStore({ reducer: { users: usersReducer } });
    await fresh.dispatch(updateStaff({ id: "1", body: { displayName: "Ann" } }));
    expect(fresh.getState().users.list.data).toEqual([{ ...ada, displayName: "Ann" }]);
    vi.mocked(usersService.update).mockRejectedValue(new Error("down"));
    await fresh.dispatch(updateStaff({ id: "1", body: {} }));
    expect(fresh.getState().users.update.error).toBe("Could not update this user");
  });
});
