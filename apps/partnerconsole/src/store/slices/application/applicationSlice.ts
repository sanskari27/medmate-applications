import { createSlice } from "@reduxjs/toolkit";
import type { PharmacyApplication } from "@/libs/utils/setupUtils/types";
import type { ProfileApplication } from "@/libs/utils/profileUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindApplication } from "./applicationThunks";

export type ApplicationRecord = PharmacyApplication & ProfileApplication;

export type ApplicationState = {
  application: AsyncState<ApplicationRecord>;
  submit: AsyncState<null>;
};

const initialState: ApplicationState = {
  application: idle(),
  submit: idle(),
};

const slice = createSlice({
  name: "application",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindApplication(builder),
});

export const applicationReducer = slice.reducer;
