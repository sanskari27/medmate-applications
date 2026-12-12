import type { ApplicationState } from "./applicationSlice";

export const selectApplication = (state: { application: ApplicationState }) =>
  state.application.application;
export const selectApplicationSubmit = (state: { application: ApplicationState }) =>
  state.application.submit;
