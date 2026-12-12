import { createSelector } from "@reduxjs/toolkit";
import type { PatientsState } from "./patientsSlice";
export const selectPatients = (state: { patients: PatientsState }) => state.patients.list;
export const selectPatientRows = createSelector(
  selectPatients,
  (list) => list.data?.patients ?? [],
);
export const selectPatientDetail = (state: { patients: PatientsState }) => state.patients.detail;
export const selectPatientSave = (state: { patients: PatientsState }) => state.patients.save;
export const selectPatientExport = (state: { patients: PatientsState }) => state.patients.exporting;
