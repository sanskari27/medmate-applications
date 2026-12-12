import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { RequestDecision, RequestStatus } from "@/libs/types/medicineRequests";
import { medicineRequestsService } from "@/services/medicineRequests";
import { loadThunk } from "@/store/loadThunk";
import type { MedicineRequestsState } from "./medicineRequestsTypes";

export const fetchMedicineRequests = loadThunk(
  "medicineRequests/fetchList",
  (status: RequestStatus | "all") => medicineRequestsService.list(status),
  "Could not load requests",
);
export const fetchMedicineRequest = loadThunk(
  "medicineRequests/fetchOne",
  (id: string) => medicineRequestsService.detail(id),
  "Could not load this request",
);
export const searchRequestMedicines = loadThunk(
  "medicineRequests/search",
  (q: string) => medicineRequestsService.searchMedicines(q),
  "Could not search medicines",
);
export const decideMedicineRequest = createAsyncThunk(
  "medicineRequests/decide",
  async (arg: { id: string; body: RequestDecision }, api) => {
    try {
      const detail = await medicineRequestsService.decide(arg.id, arg.body);
      const status = (api.getState() as { medicineRequests: MedicineRequestsState })
        .medicineRequests.listArgs;
      if (status) await api.dispatch(fetchMedicineRequests(status));
      return detail;
    } catch (error) {
      const fallback =
        arg.body.decision === "complete"
          ? "Could not complete this request"
          : "Could not reject this request";
      return api.rejectWithValue(problemMessage(error, fallback));
    }
  },
);
