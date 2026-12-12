import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { VerificationResult } from "@/libs/utils/setupUtils/types";
import {
  beginList,
  beginTask,
  fail,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { readApplication, submitApplication as submit } from "@/services/application";
import type { ApplicationRecord, ApplicationState } from "./applicationSlice";

export const loadApplication = createAsyncThunk<ApplicationRecord, void, { rejectValue: string }>(
  "application/load",
  (_arg, thunkApi) =>
    readApplication<ApplicationRecord>().catch((error: unknown) =>
      thunkApi.rejectWithValue(problemMessage(error, "Could not load the application")),
    ) as unknown as Promise<ApplicationRecord>,
);

export const submitApplication = createAsyncThunk<
  VerificationResult,
  FormData,
  { rejectValue: string }
>("application/submit", async (body, thunkApi) => {
  try {
    const saved = await submit<VerificationResult>(body);
    void thunkApi.dispatch(loadApplication());
    return saved;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not submit the application"),
    ) as unknown as VerificationResult;
  }
});

export function bindApplication(builder: ActionReducerMapBuilder<ApplicationState>) {
  builder
    .addCase(loadApplication.pending, (state) => beginList(state.application))
    .addCase(loadApplication.fulfilled, (state, action) =>
      succeed(state.application, action.payload),
    )
    .addCase(loadApplication.rejected, (state, action) => {
      fail(state.application, rejectedText(action.payload, "Could not load the application"));
    })
    .addCase(submitApplication.pending, (state) => beginTask(state.submit))
    .addCase(submitApplication.fulfilled, (state) => succeedTask(state.submit))
    .addCase(submitApplication.rejected, (state, action) => {
      fail(state.submit, rejectedText(action.payload, "Could not submit the application"));
    });
}
