import { createSlice, isAnyOf } from "@reduxjs/toolkit";
import { markSucceeded } from "@/libs/types/asyncState";
import { bindAsync } from "@/store/bindAsync";
import { confirmEmail, fetchAlertEmail, fetchRecoveryStatus, sendEmailCode } from "./accountThunks";
import { accountInitialState } from "./accountTypes";

const slice = createSlice({
  name: "account",
  initialState: accountInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(
      builder,
      fetchAlertEmail,
      (state) => state.email,
      "Could not load your email address",
    );
    bindAsync(
      builder,
      fetchRecoveryStatus,
      (state) => state.recovery,
      "Could not load your recovery codes",
    );
    builder.addMatcher(
      isAnyOf(sendEmailCode.fulfilled, confirmEmail.fulfilled),
      (state, action) => {
        markSucceeded(state.email, action.payload, { key: "", loadedAt: action.meta.loadedAt });
        // A load that started before this change must not put the old state back.
        state.email.requestId = undefined;
      },
    );
  },
});

export const accountReducer = slice.reducer;
