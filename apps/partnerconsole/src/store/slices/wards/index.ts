export { wardsReducer } from "./wardsSlice";
export {
  admitPatientRequest,
  createWardRequest,
  dischargePatientRequest,
  loadAdmissions,
  loadWards,
  transferPatientRequest,
  updateWardRequest,
} from "./wardsThunks";
export { selectAdmissions, selectWardSave, selectWards } from "./wardsSelectors";
