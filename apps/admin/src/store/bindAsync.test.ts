import { configureStore, createAsyncThunk, createSlice } from "@reduxjs/toolkit";
import { describe, expect, it } from "vitest";
import { idle } from "@/libs/types/asyncState";
import { bindAsync } from "./bindAsync";

const boom = createAsyncThunk<string>("probe/boom", async () => {
  throw new Error("down");
});

const slice = createSlice({
  name: "probe",
  initialState: { box: idle<string>() },
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, boom, (state) => state.box, "Could not finish");
  },
});

describe("bindAsync", () => {
  it("uses the fallback when a rejection has no string payload", async () => {
    const store = configureStore({ reducer: slice.reducer });
    await store.dispatch(boom());
    expect(store.getState().box).toMatchObject({ status: "failed", error: "Could not finish" });
  });
});
