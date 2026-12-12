import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { AdmissionOne, PayMode, WardList, WardPayload } from "@/libs/utils/wardsUtils/model";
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
  admitPatient,
  createWard,
  dischargePatient,
  listAdmissions,
  listWards,
  transferPatient,
  updateWard,
  type AdmitBody,
} from "@/services/wards";
import { attempt } from "@/store/attempt";
import type { WardsState } from "./wardsSlice";

async function refresh(thunkApi: { dispatch: (action: unknown) => unknown }) {
  void thunkApi.dispatch(loadWards());
  void thunkApi.dispatch(loadAdmissions());
}

export const loadWards = createAsyncThunk<WardList, void, { rejectValue: string }>(
  "wards/load",
  (_arg, thunkApi) => attempt(() => listWards(), "Could not load wards", thunkApi.rejectWithValue),
);
export const loadAdmissions = createAsyncThunk<
  import("@/libs/utils/wardsUtils/model").AdmissionList,
  void,
  { rejectValue: string }
>("wards/admissions", (_arg, thunkApi) =>
  attempt(() => listAdmissions(), "Could not load wards", thunkApi.rejectWithValue),
);
export const createWardRequest = createAsyncThunk<null, WardPayload, { rejectValue: string }>(
  "wards/create",
  async (body, thunkApi) => {
    try {
      await createWard(body);
      refresh(thunkApi);
      return null;
    } catch (error) {
      return thunkApi.rejectWithValue(
        problemMessage(error, "Could not add this ward"),
      ) as unknown as null;
    }
  },
);
export const updateWardRequest = createAsyncThunk<
  null,
  { id: string; body: Partial<WardPayload> },
  { rejectValue: string }
>("wards/update", async (input, thunkApi) => {
  try {
    await updateWard(input.id, input.body);
    refresh(thunkApi);
    return null;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not update this ward"),
    ) as unknown as null;
  }
});
export const admitPatientRequest = createAsyncThunk<
  AdmissionOne,
  AdmitBody,
  { rejectValue: string }
>("wards/admit", async (body, thunkApi) => {
  try {
    const saved = await admitPatient(body);
    refresh(thunkApi);
    return saved;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not admit this patient"),
    ) as unknown as AdmissionOne;
  }
});
export const transferPatientRequest = createAsyncThunk<
  null,
  { id: string; wardId: string; bed: string },
  { rejectValue: string }
>("wards/transfer", async (input, thunkApi) => {
  try {
    await transferPatient(input.id, input.wardId, input.bed);
    refresh(thunkApi);
    return null;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not transfer this patient"),
    ) as unknown as null;
  }
});
export const dischargePatientRequest = createAsyncThunk<
  null,
  { id: string; payMode: PayMode | null },
  { rejectValue: string }
>("wards/discharge", async (input, thunkApi) => {
  try {
    await dischargePatient(input.id, input.payMode);
    refresh(thunkApi);
    return null;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not discharge this patient"),
    ) as unknown as null;
  }
});

export function bindWards(builder: ActionReducerMapBuilder<WardsState>) {
  builder
    .addCase(loadWards.pending, (state) => beginList(state.wards))
    .addCase(loadWards.fulfilled, (state, action) => succeed(state.wards, action.payload))
    .addCase(loadWards.rejected, (state, action) =>
      fail(state.wards, rejectedText(action.payload, "Could not load wards")),
    )
    .addCase(loadAdmissions.pending, (state) => beginList(state.admissions))
    .addCase(loadAdmissions.fulfilled, (state, action) => succeed(state.admissions, action.payload))
    .addCase(loadAdmissions.rejected, (state, action) =>
      fail(state.admissions, rejectedText(action.payload, "Could not load wards")),
    )
    .addCase(createWardRequest.pending, (state) => beginTask(state.save))
    .addCase(updateWardRequest.pending, (state) => beginTask(state.save))
    .addCase(admitPatientRequest.pending, (state) => beginTask(state.save))
    .addCase(transferPatientRequest.pending, (state) => beginTask(state.save))
    .addCase(dischargePatientRequest.pending, (state) => beginTask(state.save))
    .addCase(createWardRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(updateWardRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(admitPatientRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(transferPatientRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(dischargePatientRequest.fulfilled, (state) => succeedTask(state.save))
    .addCase(createWardRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not add this ward")),
    )
    .addCase(updateWardRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not update this ward")),
    )
    .addCase(admitPatientRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not admit this patient")),
    )
    .addCase(transferPatientRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not transfer this patient")),
    )
    .addCase(dischargePatientRequest.rejected, (state, action) =>
      fail(state.save, rejectedText(action.payload, "Could not discharge this patient")),
    );
}
