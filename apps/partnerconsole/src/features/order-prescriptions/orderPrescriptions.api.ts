import { createApi } from "@reduxjs/toolkit/query/react";
import { apiClient } from "@/services/api";
import type { DecisionBody, StaffOrder, StaffOrderList } from "./types";

export const orderPrescriptionsApi = createApi({
  reducerPath: "orderPrescriptionsApi",
  baseQuery: apiClient,
  tagTypes: ["PharmacyOrderPrescription"],
  endpoints: (build) => ({
    listPharmacyOrderPrescriptions: build.query<StaffOrderList, void>({
      query: () => ({ url: "/api/v1/pharmacy/order-prescriptions" }),
      providesTags: ["PharmacyOrderPrescription"],
    }),
    pharmacyOrderPrescriptionDetail: build.query<StaffOrder, string>({
      query: (id) => ({ url: `/api/v1/pharmacy/order-prescriptions/${id}` }),
      providesTags: ["PharmacyOrderPrescription"],
    }),
    decidePharmacyOrderPrescription: build.mutation<StaffOrder, { id: string; body: DecisionBody }>(
      {
        query: ({ id, body }) => ({
          url: `/api/v1/pharmacy/order-prescriptions/${id}/decision`,
          method: "POST",
          body,
        }),
        invalidatesTags: ["PharmacyOrderPrescription"],
      },
    ),
    readPharmacyOrderPrescriptionFile: build.query<Blob, string>({
      query: (id) => ({
        url: `/api/v1/pharmacy/order-prescriptions/${id}/file`,
        responseHandler: (response) => {
          if (!response.ok) throw new Error("Prescription file was not read");
          return response.blob();
        },
      }),
    }),
  }),
});

export const {
  useListPharmacyOrderPrescriptionsQuery,
  usePharmacyOrderPrescriptionDetailQuery,
  useDecidePharmacyOrderPrescriptionMutation,
  useReadPharmacyOrderPrescriptionFileQuery,
} = orderPrescriptionsApi;
