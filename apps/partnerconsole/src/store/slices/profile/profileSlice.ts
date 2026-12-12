import { createSlice } from "@reduxjs/toolkit";
import type { ProfileSaveResult } from "@/libs/utils/profileUtils/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindProfile } from "./profileThunks";

export type ProfileState = {
  save: AsyncState<ProfileSaveResult>;
};

const initialState: ProfileState = { save: idle() };

const slice = createSlice({
  name: "profile",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindProfile(builder),
});

export const profileReducer = slice.reducer;
