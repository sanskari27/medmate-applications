import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { DecisionBody } from "@/libs/types/prescriptions";
import { prescriptionsService, type PrescriptionQuery } from "@/services/prescriptions";
import { loadThunk } from "@/store/loadThunk";

export const fetchPrescriptions = loadThunk(
  "prescriptions/fetchList",
  (query: PrescriptionQuery) => prescriptionsService.list(query),
  "Could not load prescriptions",
);
export const fetchPrescription = loadThunk(
  "prescriptions/fetchOne",
  (id: string) => prescriptionsService.detail(id),
  "Could not load this prescription",
);
export const decidePrescription = createAsyncThunk(
  "prescriptions/decide",
  async (arg: { id: string; body: DecisionBody }, api) => {
    try {
      return await prescriptionsService.decide(arg.id, arg.body);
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
  (arg: string | { id: string; page: number }) =>
    typeof arg === "string"
      ? prescriptionsService.readFile(arg)
      : prescriptionsService.readFile(arg.id, arg.page),
  "Could not open this file",
);
