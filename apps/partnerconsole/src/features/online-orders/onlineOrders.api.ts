import { createApi } from "@reduxjs/toolkit/query/react";
import { apiClient } from "@/services/api";
import type { DecisionBody, OnlineOrder, OnlineOrderList } from "./types";

export const onlineOrdersApi = createApi({
  reducerPath: "onlineOrdersApi",
  baseQuery: apiClient,
  tagTypes: ["OnlineOrder"],
  endpoints: (build) => ({
    listOnlineOrders: build.query<OnlineOrderList, void>({
      query: () => ({ url: "/api/v1/pharmacy/online-orders" }),
      providesTags: ["OnlineOrder"],
    }),
    onlineOrderDetail: build.query<OnlineOrder, string>({
      query: (id) => ({ url: `/api/v1/pharmacy/online-orders/${id}` }),
      providesTags: ["OnlineOrder"],
    }),
    decideOnlineOrder: build.mutation<OnlineOrder, { id: string; body: DecisionBody }>({
      query: ({ id, body }) => ({
        url: `/api/v1/pharmacy/online-orders/${id}/decision`,
        method: "POST",
        body,
      }),
      invalidatesTags: ["OnlineOrder"],
    }),
  }),
});

export const { useListOnlineOrdersQuery, useOnlineOrderDetailQuery, useDecideOnlineOrderMutation } =
  onlineOrdersApi;
