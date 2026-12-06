import { createApi } from "@reduxjs/toolkit/query/react";
import { apiClient } from "@/services/api";
import type { AdminOrderDetail, OrderListQuery, OrderListResponse } from "../types";

function listParams(query: OrderListQuery) {
  const params: Record<string, string | number> = {
    page: query.page,
    size: query.size,
  };
  if (query.q?.trim()) params.q = query.q.trim();
  if (query.status) params.status = query.status;
  if (query.paymentStatus) params.paymentStatus = query.paymentStatus;
  if (query.paymentMethod) params.paymentMethod = query.paymentMethod;
  if (query.deliveryType) params.deliveryType = query.deliveryType;
  if (query.prescription && query.prescription !== "any") {
    params.prescription = query.prescription;
  }
  if (query.from) params.from = query.from;
  if (query.to) params.to = query.to;
  if (query.sort && query.sort !== "newest") params.sort = query.sort;
  return params;
}

export const ordersApi = createApi({
  reducerPath: "ordersApi",
  baseQuery: apiClient,
  tagTypes: ["AdminOrder"],
  endpoints: (build) => ({
    listOrders: build.query<OrderListResponse, OrderListQuery>({
      query: (query) => ({
        url: "/api/v1/admin/orders",
        params: listParams(query),
      }),
      providesTags: ["AdminOrder"],
    }),
    orderDetail: build.query<AdminOrderDetail, string>({
      query: (id) => ({ url: `/api/v1/admin/orders/${id}` }),
      providesTags: ["AdminOrder"],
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
    readParcelPhoto: build.query<Blob, string>({
      query: (id) => ({
        url: `/api/v1/admin/orders/${id}/parcel-photo`,
        responseHandler: (response) => {
          if (!response.ok) throw new Error("Sealed parcel photo was not read");
          return response.blob();
        },
      }),
    }),
  }),
});

export const {
  useListOrdersQuery,
  useOrderDetailQuery,
  useReadOrderPrescriptionFileQuery,
  useReadParcelPhotoQuery,
} = ordersApi;
