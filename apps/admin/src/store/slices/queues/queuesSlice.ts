import { createSlice } from "@reduxjs/toolkit";
import type { QueueKey } from "@/libs/types/queues";
import { fetchQueueCount } from "./queuesThunks";

/** null: the count could not be loaded, and the menu shows a dash. */
export type QueuesState = Partial<Record<QueueKey, number | null>>;

const initialState: QueuesState = {};

const queuesSlice = createSlice({
  name: "queues",
  initialState,
  reducers: {},
  extraReducers: (builder) => {
    builder
      .addCase(fetchQueueCount.fulfilled, (state, action) => {
        state[action.meta.arg] = action.payload;
      })
      .addCase(fetchQueueCount.rejected, (state, action) => {
        state[action.meta.arg] = null;
      });
  },
});
export const queuesReducer = queuesSlice.reducer;
