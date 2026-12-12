import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";

export function loadThunk<Arg, Result>(
  type: string,
  work: (arg: Arg) => Promise<Result>,
  fallback: string,
) {
  return createAsyncThunk<Result, Arg, { rejectValue: string }>(
    type,
    async (arg, { rejectWithValue }) => {
      try {
        return await work(arg);
      } catch (error) {
        return rejectWithValue(problemMessage(error, fallback));
      }
    },
  );
}
