import { createSlice } from "@reduxjs/toolkit";
import type { Offer } from "@/libs/utils/offersUtils/model";
import type { OnlineOffer } from "@/libs/utils/offersUtils/online";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindOffers } from "./offersThunks";

export type OffersState = {
  list: AsyncState<{ offers: Offer[] }>;
  online: AsyncState<{ coupons: OnlineOffer[] }>;
  save: AsyncState<null>;
  remove: AsyncState<null>;
};

const initialState: OffersState = {
  list: idle(),
  online: idle(),
  save: idle(),
  remove: idle(),
};

const slice = createSlice({
  name: "offers",
  initialState,
  reducers: {},
  extraReducers: (builder) => bindOffers(builder),
});

export const offersReducer = slice.reducer;
