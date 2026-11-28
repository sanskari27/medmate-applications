import { createApi } from "@reduxjs/toolkit/query/react";
import { apiClient } from "@/services/api";
import type {
  DecisionBody,
  PrescriptionDetail,
  PrescriptionStatus,
  PrescriptionSummary,
  StockedMedicine,
} from "../types";

export type PrescriptionPage = {
  uploads: PrescriptionSummary[];
};

export const prescriptionsApi = createApi({
  reducerPath: "prescriptionsApi",
  baseQuery: apiClient,
  tagTypes: ["Prescription"],
  endpoints: (build) => ({
    listPrescriptions: build.query<PrescriptionPage, PrescriptionStatus | "all">({
      query: (status) => ({
        url: "/api/v1/prescription-uploads",
        params: status === "all" ? undefined : { status },
      }),
      providesTags: ["Prescription"],
    }),
    prescriptionDetail: build.query<PrescriptionDetail, string>({
      query: (id) => ({ url: `/api/v1/prescription-uploads/${id}` }),
      providesTags: ["Prescription"],
    }),
    searchMedicines: build.query<{ medicines: StockedMedicine[] }, string>({
      query: (q) => ({ url: "/api/v1/prescription-uploads/medicines", params: { q } }),
    }),
    decidePrescription: build.mutation<PrescriptionDetail, { id: string; body: DecisionBody }>({
      query: ({ id, body }) => ({
        url: `/api/v1/prescription-uploads/${id}/decision`,
        method: "POST",
        body,
      }),
      invalidatesTags: ["Prescription"],
    }),
    readPrescriptionFile: build.query<Blob, string>({
      query: (id) => ({
        url: `/api/v1/prescription-uploads/${id}/file`,
        responseHandler: (response) => {
          if (!response.ok) throw new Error("Prescription file was not read");
          return response.blob();
        },
      }),
    }),
  }),
});

export const {
  useListPrescriptionsQuery,
  usePrescriptionDetailQuery,
  useLazySearchMedicinesQuery,
  useDecidePrescriptionMutation,
  useReadPrescriptionFileQuery,
} = prescriptionsApi;
