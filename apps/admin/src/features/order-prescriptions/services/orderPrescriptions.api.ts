import { createApi } from "@reduxjs/toolkit/query/react";
import { apiClient } from "@/services/api";
import type { DecisionBody, OrderPrescriptionFilter, StaffOrder, StaffOrderList } from "../types";

export const orderPrescriptionsApi = createApi({
  reducerPath: "orderPrescriptionsApi",
  baseQuery: apiClient,
  tagTypes: ["OrderPrescription"],
  endpoints: (build) => ({
    listOrderPrescriptions: build.query<StaffOrderList, OrderPrescriptionFilter>({
      query: (status) => ({
        url: "/api/v1/admin/order-prescriptions",
        params: { status },
      }),
      providesTags: ["OrderPrescription"],
    }),
    orderPrescriptionDetail: build.query<StaffOrder, string>({
      query: (id) => ({ url: `/api/v1/admin/order-prescriptions/${id}` }),
      providesTags: ["OrderPrescription"],
    }),
    decideOrderPrescription: build.mutation<StaffOrder, { id: string; body: DecisionBody }>({
      query: ({ id, body }) => ({
        url: `/api/v1/admin/order-prescriptions/${id}/decision`,
        method: "POST",
        body,
      }),
      invalidatesTags: ["OrderPrescription"],
    }),
    readOrderPrescriptionFile: build.query<Blob, string>({
      query: (id) => ({
        url: `/api/v1/admin/order-prescriptions/${id}/file`,
        responseHandler: (response) => {
          if (!response.ok) throw new Error("Prescription file was not read");
          return response.blob();
        },
      }),
    }),
  }),
});

export const {
  useListOrderPrescriptionsQuery,
  useOrderPrescriptionDetailQuery,
  useDecideOrderPrescriptionMutation,
  useReadOrderPrescriptionFileQuery,
} = orderPrescriptionsApi;
