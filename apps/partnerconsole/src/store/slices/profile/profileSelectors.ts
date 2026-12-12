import type { ProfileState } from "./profileSlice";

export const selectProfileSave = (state: { profile: ProfileState }) => state.profile.save;
