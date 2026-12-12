import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { DecisionBody, PrescriptionStatus } from "@/libs/types/prescriptions";
import { prescriptionsService } from "@/services/prescriptions";
import { loadThunk } from "@/store/loadThunk";
import type { PrescriptionsState } from "./prescriptionsTypes";

export const fetchPrescriptions = loadThunk(
  "prescriptions/fetchList",
  (status: PrescriptionStatus | "all") => prescriptionsService.list(status),
  "Could not load prescriptions",
);
export const fetchPrescription = loadThunk(
  "prescriptions/fetchOne",
  (id: string) => prescriptionsService.detail(id),
  "Could not load this prescription",
);
export const searchPrescriptionMedicines = loadThunk(
  "prescriptions/search",
  (q: string) => prescriptionsService.searchMedicines(q),
  "Could not search medicines",
);
export const decidePrescription = createAsyncThunk(
  "prescriptions/decide",
  async (arg: { id: string; body: DecisionBody }, api) => {
    try {
      const detail = await prescriptionsService.decide(arg.id, arg.body);
      const status = (api.getState() as { prescriptions: PrescriptionsState }).prescriptions
        .listArgs;
      if (status) await api.dispatch(fetchPrescriptions(status));
      return detail;
    } catch (error) {
      const fallback =
        arg.body.decision === "approve"
          ? "Could not approve this prescription"
          : "Could not reject this prescription";
      return api.rejectWithValue(problemMessage(error, fallback));
    }
  },
);
export const readPrescriptionFile = loadThunk(
  "prescriptions/readFile",
  (id: string) => prescriptionsService.readFile(id),
  "Could not open this file",
);
