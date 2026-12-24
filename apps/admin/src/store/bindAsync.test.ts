import { configureStore, createAsyncThunk, createSlice } from "@reduxjs/toolkit";
import { describe, expect, it } from "vitest";
import { idle } from "@/libs/types/asyncState";
import { bindAsync } from "./bindAsync";
import { loadThunk } from "./loadThunk";

const boom = createAsyncThunk<string>("probe/boom", async () => {
  throw new Error("down");
});

const waiting = new Map<string, { resolve: (value: string) => void; reject: () => void }>();
const read = loadThunk(
  "probe/read",
  (id: string) =>
    new Promise<string>((resolve, reject) =>
      waiting.set(id, { resolve, reject: () => reject(new Error("late")) }),
    ),
  "Could not read",
);

const slice = createSlice({
  name: "probe",
  initialState: { box: idle<string>(), seen: [] as string[] },
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, boom, (state) => state.box, "Could not finish");
    bindAsync(builder, read, (state) => state.box, "Could not read", {
      fulfilled: (state, value) => void state.seen.push(value),
    });
  },
});

describe("bindAsync", () => {
  it("uses the fallback when a rejection has no string payload", async () => {
    const store = configureStore({ reducer: slice.reducer });
    await store.dispatch(boom());
    expect(store.getState().box).toMatchObject({ status: "failed", error: "Could not finish" });
  });

  it("keeps the answer to the newest request when an older one arrives later", async () => {
    const store = configureStore({ reducer: slice.reducer });
    const old = store.dispatch(read("old"));
    const lost = store.dispatch(read("lost"));
    const newest = store.dispatch(read("new"));
    waiting.get("new")!.resolve("new rows");
    await newest;
    waiting.get("old")!.resolve("old rows");
    waiting.get("lost")!.reject();
    await Promise.all([old, lost]);

    const { box, seen } = store.getState();
    expect(box).toMatchObject({ status: "succeeded", data: "new rows", key: '"new"', error: null });
    expect(box.loadedAt).toBeGreaterThan(0);
    expect(seen).toEqual(["new rows", "old rows"]);
  });

  // 04: the error and its "Try again" stay on screen while the same request runs again.
  it("keeps the error of a request until its next answer, and drops it for another one", async () => {
    const store = configureStore({ reducer: slice.reducer });
    const first = store.dispatch(read("a"));
    waiting.get("a")!.reject();
    await first;
    const again = store.dispatch(read("a"));
    expect(store.getState().box).toMatchObject({ status: "loading", error: "Could not read" });
    waiting.get("a")!.resolve("rows");
    await again;
    expect(store.getState().box).toMatchObject({ status: "succeeded", error: null });

    const failed = store.dispatch(read("a"));
    waiting.get("a")!.reject();
    await failed;
    const other = store.dispatch(read("b"));
    expect(store.getState().box).toMatchObject({ status: "loading", error: null });
    waiting.get("b")!.resolve("rows");
    await other;
  });
});
