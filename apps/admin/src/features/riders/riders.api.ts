import { createApi } from "@reduxjs/toolkit/query/react";
import { apiClient } from "@/services/api";
import type { RiderDetail, RiderPage, RiderStatus, RiderWorkRates } from "./model";

export type ReviewBody = {
  decision: "approve" | "reject";
  comment?: string;
};

export const ridersApi = createApi({
  reducerPath: "ridersApi",
  baseQuery: apiClient,
  tagTypes: ["Rider", "RiderWorkRates"],
  endpoints: (build) => ({
    listRiders: build.query<RiderPage, { page: number; size: number; status?: RiderStatus }>({
      query: ({ page, size, status }) => {
        const params: Record<string, string | number> = { page, size };
        if (status) params.status = status;
        return { url: "/api/v1/admin/riders", params };
      },
      providesTags: ["Rider"],
    }),
    riderDetail: build.query<RiderDetail, string>({
      query: (accountId) => ({ url: `/api/v1/admin/riders/${accountId}` }),
      providesTags: ["Rider"],
    }),
    reviewRider: build.mutation<
      {
        accountId: string;
        verificationStatus: string;
        reviewComment: string | null;
        online: boolean;
      },
      { accountId: string; body: ReviewBody }
    >({
      query: ({ accountId, body }) => ({
        url: `/api/v1/admin/riders/${accountId}/review`,
        method: "POST",
        body,
      }),
      invalidatesTags: ["Rider"],
    }),
    riderWorkRates: build.query<RiderWorkRates, void>({
      query: () => ({ url: "/api/v1/admin/rider-work-rates" }),
      providesTags: ["RiderWorkRates"],
    }),
    saveRiderWorkRates: build.mutation<RiderWorkRates, RiderWorkRates>({
      query: (body) => ({
        url: "/api/v1/admin/rider-work-rates",
        method: "PUT",
        body,
      }),
      invalidatesTags: ["RiderWorkRates"],
    }),
    readRiderFile: build.query<Blob, string>({
      query: (url) => ({
        url,
        responseHandler: (response) => {
          if (!response.ok) throw new Error("Document was not read");
          return response.blob();
        },
      }),
    }),
  }),
});

export const {
  useListRidersQuery,
  useRiderDetailQuery,
  useReviewRiderMutation,
  useReadRiderFileQuery,
  useRiderWorkRatesQuery,
  useSaveRiderWorkRatesMutation,
} = ridersApi;
