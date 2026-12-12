import { createSlice } from "@reduxjs/toolkit";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { RackList } from "@/services/racks";
import { bindRacks } from "./racksThunks";

export type RacksState = {
  list: AsyncState<RackList>;
  save: AsyncState<null>;
};

const initialState: RacksState = { list: idle(), save: idle() };

const slice = createSlice({
  name: "racks",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindRacks(builder),
});

export const racksReducer = slice.reducer;
