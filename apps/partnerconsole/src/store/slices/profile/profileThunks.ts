import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { ProfileSaveResult } from "@/libs/utils/profileUtils/model";
import { beginTask, fail, rejectedText, succeed } from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { updateProfile } from "@/services/profile";
import { loadApplication } from "@/store/slices/application/applicationThunks";
import type { ProfileState } from "./profileSlice";

export const saveProfile = createAsyncThunk<ProfileSaveResult, FormData, { rejectValue: string }>(
  "profile/save",
  async (body, thunkApi) => {
    try {
      const saved = await updateProfile(body);
      await thunkApi.dispatch(loadApplication());
      return saved;
    } catch (error) {
      return thunkApi.rejectWithValue(
        problemMessage(error, "Could not save the profile"),
      ) as unknown as ProfileSaveResult;
    }
  },
);

export function bindProfile(builder: ActionReducerMapBuilder<ProfileState>) {
  builder
    .addCase(saveProfile.pending, (state) => beginTask(state.save))
    .addCase(saveProfile.fulfilled, (state, action) => succeed(state.save, action.payload))
    .addCase(saveProfile.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save the profile"));
    });
}
