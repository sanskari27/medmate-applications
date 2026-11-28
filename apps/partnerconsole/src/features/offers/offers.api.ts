import { createApi } from "@reduxjs/toolkit/query/react";
import { apiClient } from "@/services/api";
import type { Offer, OfferPayload } from "./model";
import type { OnlineOffer } from "./online";

export const offersApi = createApi({
  reducerPath: "offersApi",
  baseQuery: apiClient,
  tagTypes: ["Offers", "OnlineOffers"],
  endpoints: (build) => ({
    listOffers: build.query<{ offers: Offer[] }, void>({
      query: () => ({ url: "/pharmacy/offers" }),
      providesTags: ["Offers"],
    }),
    createOffer: build.mutation<{ offer: Offer }, OfferPayload>({
      query: (body) => ({ url: "/pharmacy/offers", method: "POST", body }),
      invalidatesTags: ["Offers"],
    }),
    updateOffer: build.mutation<
      { offer: Offer },
      { id: string; body: Partial<OfferPayload> & { active?: boolean } }
    >({
      query: ({ id, body }) => ({
        url: `/pharmacy/offers/${encodeURIComponent(id)}`,
        method: "PATCH",
        body,
      }),
      invalidatesTags: ["Offers"],
    }),
    deleteOffer: build.mutation<void, string>({
      query: (id) => ({
        url: `/pharmacy/offers/${encodeURIComponent(id)}`,
        method: "DELETE",
      }),
      invalidatesTags: ["Offers"],
    }),
    listOnlineOffers: build.query<{ coupons: OnlineOffer[] }, void>({
      query: () => ({ url: "/pharmacy/coupons" }),
      providesTags: ["OnlineOffers"],
    }),
    createOnlineOffer: build.mutation<{ coupon: OnlineOffer }, FormData>({
      query: (body) => ({ url: "/pharmacy/coupons", method: "POST", body }),
      invalidatesTags: ["OnlineOffers"],
    }),
    updateOnlineOffer: build.mutation<{ coupon: OnlineOffer }, { id: string; body: FormData }>({
      query: ({ id, body }) => ({
        url: `/pharmacy/coupons/${encodeURIComponent(id)}`,
        method: "PUT",
        body,
      }),
      invalidatesTags: ["OnlineOffers"],
    }),
  }),
});

export const {
  useListOffersQuery,
  useCreateOfferMutation,
  useUpdateOfferMutation,
  useDeleteOfferMutation,
  useListOnlineOffersQuery,
  useCreateOnlineOfferMutation,
  useUpdateOnlineOfferMutation,
} = offersApi;
