import { createSelector } from "@reduxjs/toolkit";
import type { HospitalsState } from "./hospitalsSlice";

export function selectHospitals(state: { hospitals: HospitalsState }) {
  return state.hospitals.list;
}

export const selectHospitalRows = createSelector(
  selectHospitals,
  (list) => list.data?.hospitals ?? [],
);

export function selectHospitalDetail(state: { hospitals: HospitalsState }) {
  return state.hospitals.detail;
}

export function selectHospitalSave(state: { hospitals: HospitalsState }) {
  return state.hospitals.save;
}
