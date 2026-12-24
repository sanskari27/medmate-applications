import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { RequestDecision } from "@/libs/types/medicineRequests";
import { medicineRequestsService, type RequestQuery } from "@/services/medicineRequests";
import { loadThunk } from "@/store/loadThunk";

export const fetchMedicineRequests = loadThunk(
  "medicineRequests/fetchList",
  (query: RequestQuery) => medicineRequestsService.list(query),
  "Could not load requests",
);
export const fetchMedicineRequest = loadThunk(
  "medicineRequests/fetchOne",
  (id: string) => medicineRequestsService.detail(id),
  "Could not load this request",
);
export const decideMedicineRequest = createAsyncThunk(
  "medicineRequests/decide",
  async (arg: { id: string; body: RequestDecision }, api) => {
    try {
      return await medicineRequestsService.decide(arg.id, arg.body);
    } catch (error) {
      const fallback =
        arg.body.decision === "complete"
          ? "Could not complete this request"
          : "Could not reject this request";
      return api.rejectWithValue(problemMessage(error, fallback));
    }
  },
);
