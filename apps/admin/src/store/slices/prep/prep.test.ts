import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { prepService } from "@/services/prep";
import { prepReducer } from "./prepSlice";
import { createPrep, deletePrep, fetchPreps, renamePrep, savePrepLines } from "./prepThunks";
vi.mock("@/services/prep", () => ({
  prepService: {
    list: vi.fn(),
    read: vi.fn(),
    create: vi.fn(),
    rename: vi.fn(),
    saveLines: vi.fn(),
    remove: vi.fn(),
  },
}));
describe("prep slice", () => {
  it("stores lists after a successful load", async () => {
    vi.mocked(prepService.list).mockResolvedValue({ lists: [] });
    const store = configureStore({ reducer: { prep: prepReducer } });
    await store.dispatch(fetchPreps());
    expect(store.getState().prep.list.status).toBe("succeeded");
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(prepService.list).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { prep: prepReducer } });
    await store.dispatch(fetchPreps());
    expect(store.getState().prep.list.error).toBe("Not available");
  });

  it("creates, renames, saves, and deletes a list", async () => {
    vi.mocked(prepService.list).mockResolvedValue({ lists: [] });
    vi.mocked(prepService.read).mockResolvedValue({ list: { id: "l1" } } as never);
    vi.mocked(prepService.create).mockResolvedValue({ list: { id: "l1" } } as never);
    vi.mocked(prepService.rename).mockResolvedValue({ list: { id: "l1" } } as never);
    vi.mocked(prepService.saveLines).mockResolvedValue({ list: { id: "l1" } } as never);
    vi.mocked(prepService.remove).mockResolvedValue(undefined);
    const store = configureStore({ reducer: { prep: prepReducer } });
    await store.dispatch(createPrep({ name: "Morning" }));
    await store.dispatch(renamePrep({ id: "l1", name: "Evening" }));
    await store.dispatch(savePrepLines({ id: "l1", lines: [] }));
    await store.dispatch(deletePrep("l1"));
    expect(store.getState().prep.remove.status).toBe("succeeded");
    vi.mocked(prepService.create).mockRejectedValue(new Error("down"));
    vi.mocked(prepService.rename).mockRejectedValue(new Error("down"));
    vi.mocked(prepService.saveLines).mockRejectedValue(new Error("down"));
    vi.mocked(prepService.remove).mockRejectedValue(new Error("down"));
    await store.dispatch(createPrep({ name: "Morning" }));
    await store.dispatch(renamePrep({ id: "l1", name: "Evening" }));
    await store.dispatch(savePrepLines({ id: "l1", lines: [] }));
    await store.dispatch(deletePrep("l1"));
    expect(store.getState().prep.create.error).toBe("Could not create the list.");
    expect(store.getState().prep.rename.error).toBe("Could not rename the list.");
    expect(store.getState().prep.lines.error).toBe("Could not save the list.");
    expect(store.getState().prep.remove.error).toBe("Could not delete the list.");
  });
});
