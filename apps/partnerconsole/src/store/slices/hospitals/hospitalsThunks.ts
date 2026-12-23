import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type {
  HospitalDetail,
  HospitalDraft,
  HospitalList,
} from "@/libs/utils/hospitalsUtils/model";
import {
  beginList,
  beginTask,
  fail,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  createHospital,
  listHospitals,
  readHospital,
  repayHospital,
  updateHospital,
} from "@/services/hospitals";
import { attempt } from "@/store/attempt";
import type { HospitalsState } from "./hospitalsSlice";

export const loadHospitals = createAsyncThunk<HospitalList, string, { rejectValue: string }>(
  "hospitals/load",
  (q, thunkApi) =>
    attempt(() => listHospitals(q), "Could not load hospitals", thunkApi.rejectWithValue),
);

export const readHospitalDetail = createAsyncThunk<HospitalDetail, string, { rejectValue: string }>(
  "hospitals/detail",
  (id, thunkApi) =>
    attempt(() => readHospital(id), "Could not load this hospital", thunkApi.rejectWithValue),
);

export const saveHospitalRequest = createAsyncThunk<
  HospitalList | null,
  { id?: string; body: HospitalDraft },
  { rejectValue: string }
>("hospitals/save", async (input, thunkApi) => {
  try {
    if (input.id) await updateHospital(input.id, input.body);
    else await createHospital(input.body);
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not save this hospital"),
    ) as unknown as HospitalList | null;
  }
  const query = (thunkApi.getState() as unknown as { hospitals: HospitalsState }).hospitals.query;
  try {
    return await listHospitals(query);
  } catch {
    return null;
  }
});

export const repayHospitalRequest = createAsyncThunk<
  HospitalDetail,
  { id: string; amount: string; mode: "cash" | "upi" | "card"; note?: string; key: string },
  { rejectValue: string }
>("hospitals/repay", async (input, thunkApi) => {
  try {
    await repayHospital(
      input.id,
      { amount: input.amount, mode: input.mode, note: input.note },
      input.key,
    );
    const query = (thunkApi.getState() as unknown as { hospitals: HospitalsState }).hospitals.query;
    void thunkApi.dispatch(loadHospitals(query));
    return await readHospital(input.id);
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not record this payment"),
    ) as unknown as HospitalDetail;
  }
});

export function bindHospitals(builder: ActionReducerMapBuilder<HospitalsState>) {
  builder
    .addCase(loadHospitals.pending, (state, action) => {
      state.query = action.meta.arg;
      beginList(state.list);
    })
    .addCase(loadHospitals.fulfilled, (state, action) => succeed(state.list, action.payload))
    .addCase(loadHospitals.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load hospitals"));
    })
    .addCase(readHospitalDetail.pending, (state) => beginList(state.detail))
    .addCase(readHospitalDetail.fulfilled, (state, action) => succeed(state.detail, action.payload))
    .addCase(readHospitalDetail.rejected, (state, action) => {
      fail(state.detail, rejectedText(action.payload, "Could not load this hospital"));
    })
    .addCase(saveHospitalRequest.pending, (state) => beginTask(state.save))
    .addCase(saveHospitalRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(saveHospitalRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save this hospital"));
    })
    .addCase(repayHospitalRequest.pending, (state) => beginTask(state.save))
    .addCase(repayHospitalRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      succeed(state.detail, action.payload);
    })
    .addCase(repayHospitalRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not record this payment"));
    });
}
