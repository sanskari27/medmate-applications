import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";

export function loadThunk<Arg, Result>(
  type: string,
  work: (arg: Arg) => Promise<Result>,
  fallback: string,
) {
  return createAsyncThunk<
    Result,
    Arg,
    { rejectValue: string; fulfilledMeta: { loadedAt: number } }
  >(type, async (arg, { rejectWithValue, fulfillWithValue }) => {
    try {
      return fulfillWithValue(await work(arg), { loadedAt: Date.now() });
    } catch (error) {
      return rejectWithValue(problemMessage(error, fallback));
    }
  });
}
