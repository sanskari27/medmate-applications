import type { OffersState } from "./offersSlice";

export const selectOffers = (state: { offers: OffersState }) => state.offers.list;
export const selectOnlineOffers = (state: { offers: OffersState }) => state.offers.online;
export const selectOfferSave = (state: { offers: OffersState }) => state.offers.save;
export const selectOfferRemove = (state: { offers: OffersState }) => state.offers.remove;
