import type { WardsState } from "./wardsSlice";
export const selectWards = (state: { wards: WardsState }) => state.wards.wards;
export const selectAdmissions = (state: { wards: WardsState }) => state.wards.admissions;
export const selectWardSave = (state: { wards: WardsState }) => state.wards.save;
