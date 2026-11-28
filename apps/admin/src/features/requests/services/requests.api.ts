import { createApi } from "@reduxjs/toolkit/query/react";
import { apiClient } from "@/services/api";
import type {
  MedicineRequestDetail,
  MedicineRequestSummary,
  RequestDecision,
  RequestStatus,
  StockedMedicine,
} from "../types";

export type RequestPage = {
  requests: MedicineRequestSummary[];
};

export const medicineRequestsApi = createApi({
  reducerPath: "medicineRequestsApi",
  baseQuery: apiClient,
  tagTypes: ["MedicineRequest"],
  endpoints: (build) => ({
    listMedicineRequests: build.query<RequestPage, RequestStatus | "all">({
      query: (status) => ({
        url: "/api/v1/medicine-requests",
        params: status === "all" ? undefined : { status },
      }),
      providesTags: ["MedicineRequest"],
    }),
    medicineRequestDetail: build.query<MedicineRequestDetail, string>({
      query: (id) => ({ url: `/api/v1/medicine-requests/${id}` }),
      providesTags: ["MedicineRequest"],
    }),
    searchRequestMedicines: build.query<{ medicines: StockedMedicine[] }, string>({
      query: (q) => ({ url: "/api/v1/medicine-requests/medicines", params: { q } }),
    }),
    decideMedicineRequest: build.mutation<
      MedicineRequestDetail,
      { id: string; body: RequestDecision }
    >({
      query: ({ id, body }) => ({
        url: `/api/v1/medicine-requests/${id}/decision`,
        method: "POST",
        body,
      }),
      invalidatesTags: ["MedicineRequest"],
    }),
  }),
});

export const {
  useListMedicineRequestsQuery,
  useMedicineRequestDetailQuery,
  useLazySearchRequestMedicinesQuery,
  useDecideMedicineRequestMutation,
} = medicineRequestsApi;
