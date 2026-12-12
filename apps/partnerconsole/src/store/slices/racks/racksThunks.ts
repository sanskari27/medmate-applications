import { createAsyncThunk, type ActionReducerMapBuilder, type AsyncThunk } from "@reduxjs/toolkit";
import {
  beginList,
  beginTask,
  fail,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { setInventoryLocation } from "@/services/inventory";
import { bulkAssignLocations, createRack, listRacks, type RackList } from "@/services/racks";
import { attempt, writeThen } from "@/store/attempt";
import type { RacksState } from "./racksSlice";

export const loadRacks = createAsyncThunk<RackList, void, { rejectValue: string }>(
  "racks/load",
  (_arg, thunkApi) => attempt(() => listRacks(), "Could not load racks", thunkApi.rejectWithValue),
);

export const addRack = createAsyncThunk<RackList | null, { rack: string }, { rejectValue: string }>(
  "racks/add",
  (body, thunkApi) =>
    writeThen(
      () => createRack(body.rack),
      () => listRacks(),
      "Could not add the rack",
      thunkApi.rejectWithValue,
    ),
);

export const assignRacks = createAsyncThunk<
  RackList | null,
  { ids: string[]; rack: string },
  { rejectValue: string }
>("racks/assign", (body, thunkApi) =>
  writeThen(
    () => bulkAssignLocations(body.ids, body.rack),
    () => listRacks(),
    "Could not assign the location",
    thunkApi.rejectWithValue,
  ),
);

export const placeProduct = createAsyncThunk<
  RackList | null,
  { productId: string; rack?: string; rackAlt?: string },
  { rejectValue: string }
>("racks/place", async (input, thunkApi) => {
  try {
    await setInventoryLocation(input.productId, { rack: input.rack, rackAlt: input.rackAlt });
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not set the location"),
    ) as unknown as RackList | null;
  }
  try {
    return await listRacks();
  } catch {
    return null;
  }
});

function saved<Arg>(
  builder: ActionReducerMapBuilder<RacksState>,
  thunk: AsyncThunk<RackList | null, Arg, { rejectValue: string }>,
  fallback: string,
) {
  builder
    .addCase(thunk.pending, (state) => beginTask(state.save))
    .addCase(thunk.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(thunk.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, fallback));
    });
}

export function bindRacks(builder: ActionReducerMapBuilder<RacksState>) {
  builder
    .addCase(loadRacks.pending, (state) => beginList(state.list))
    .addCase(loadRacks.fulfilled, (state, action) => succeed(state.list, action.payload))
    .addCase(loadRacks.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load racks"));
    });
  saved(builder, addRack, "Could not add the rack");
  saved(builder, assignRacks, "Could not assign the location");
  saved(builder, placeProduct, "Could not set the location");
}
