import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { PatientDetail, PatientList, PatientRow } from "@/libs/utils/patientsUtils/model";
import {
  beginList,
  beginTask,
  fail,
  idle,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  exportPatients,
  listPatients,
  readPatient,
  repayPatient,
  type PatientQuery,
} from "@/services/patients";
import { attempt } from "@/store/attempt";
import type { PatientsState } from "./patientsSlice";

export const loadPatients = createAsyncThunk<PatientList, PatientQuery, { rejectValue: string }>(
  "patients/load",
  (query, thunkApi) =>
    attempt(() => listPatients(query), "Could not load patients", thunkApi.rejectWithValue),
);

export const readPatientDetail = createAsyncThunk<
  { patient: PatientDetail },
  string,
  { rejectValue: string }
>("patients/read", (phone, thunkApi) =>
  attempt(() => readPatient(phone), "Could not load patients", thunkApi.rejectWithValue),
);

export const repayPatientRequest = createAsyncThunk<
  { repayment: { code: string } },
  { phone: string; body: unknown },
  { rejectValue: string }
>("patients/repay", async (input, thunkApi) => {
  try {
    const saved = await repayPatient(input.phone, input.body);
    const query = (thunkApi.getState() as unknown as { patients: PatientsState }).patients.query;
    if (query) void thunkApi.dispatch(loadPatients(query));
    void thunkApi.dispatch(readPatientDetail(input.phone));
    return saved;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not record the payment"),
    ) as unknown as {
      repayment: { code: string };
    };
  }
});

export const exportPatientsRequest = createAsyncThunk<
  { patients: PatientRow[] },
  Omit<PatientQuery, "page">,
  { rejectValue: string }
>("patients/export", (query, thunkApi) =>
  attempt(() => exportPatients(query), "Could not download patients", thunkApi.rejectWithValue),
);

export function bindPatients(builder: ActionReducerMapBuilder<PatientsState>) {
  builder
    .addCase(loadPatients.pending, (state, action) => {
      state.query = action.meta.arg;
      beginList(state.list);
    })
    .addCase(loadPatients.fulfilled, (state, action) => succeed(state.list, action.payload))
    .addCase(loadPatients.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load patients"));
    })
    .addCase(readPatientDetail.pending, (state, action) => {
      if (state.phone !== action.meta.arg) state.detail = idle();
      state.phone = action.meta.arg;
      beginList(state.detail);
    })
    .addCase(readPatientDetail.fulfilled, (state, action) => succeed(state.detail, action.payload))
    .addCase(readPatientDetail.rejected, (state, action) => {
      fail(state.detail, rejectedText(action.payload, "Could not load patients"));
    })
    .addCase(repayPatientRequest.pending, (state) => beginTask(state.save))
    .addCase(repayPatientRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(repayPatientRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not record the payment"));
    })
    .addCase(exportPatientsRequest.pending, (state) => beginTask(state.exporting))
    .addCase(exportPatientsRequest.fulfilled, (state) => succeedTask(state.exporting))
    .addCase(exportPatientsRequest.rejected, (state, action) => {
      fail(state.exporting, rejectedText(action.payload, "Could not download patients"));
    });
}
