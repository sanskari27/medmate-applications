import type { RacksState } from "./racksSlice";

export const selectRacks = (state: { racks: RacksState }) => state.racks.list;
export const selectRacksSave = (state: { racks: RacksState }) => state.racks.save;
