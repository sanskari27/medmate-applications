import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { Offer, OfferPayload } from "@/libs/utils/offersUtils/model";
import type { OnlineOffer } from "@/libs/utils/offersUtils/online";
import {
  beginList,
  beginTask,
  fail,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { attempt, writeThen } from "@/store/attempt";
import {
  createOffer,
  createOnlineOffer,
  deleteOffer,
  listOffers,
  listOnlineOffers,
  updateOffer,
  updateOnlineOffer,
} from "@/services/offers";
import type { OffersState } from "./offersSlice";

export const loadOffers = createAsyncThunk<{ offers: Offer[] }, void, { rejectValue: string }>(
  "offers/load",
  (_arg, thunkApi) =>
    attempt(() => listOffers(), "Could not load offers", thunkApi.rejectWithValue),
);

export const loadOnlineOffers = createAsyncThunk<
  { coupons: OnlineOffer[] },
  void,
  { rejectValue: string }
>("offers/loadOnline", (_arg, thunkApi) =>
  attempt(() => listOnlineOffers(), "Could not load online offers", thunkApi.rejectWithValue),
);

export const createOfferRequest = createAsyncThunk<
  { offers: Offer[] } | null,
  OfferPayload,
  { rejectValue: string }
>("offers/create", (body, thunkApi) =>
  writeThen(
    () => createOffer(body),
    () => listOffers(),
    "Could not save the offer",
    thunkApi.rejectWithValue,
  ),
);

export const updateOfferRequest = createAsyncThunk<
  { offers: Offer[] } | null,
  { id: string; body: Partial<OfferPayload> & { active?: boolean } },
  { rejectValue: string }
>("offers/update", (input, thunkApi) =>
  writeThen(
    () => updateOffer(input.id, input.body),
    () => listOffers(),
    "Could not save the offer",
    thunkApi.rejectWithValue,
  ),
);

export const deleteOfferRequest = createAsyncThunk<
  { offers: Offer[] } | null,
  string,
  { rejectValue: string }
>("offers/delete", (id, thunkApi) =>
  writeThen(
    () => deleteOffer(id),
    () => listOffers(),
    "Could not delete the offer",
    thunkApi.rejectWithValue,
  ),
);

export const saveOnlineOffer = createAsyncThunk<
  { coupons: OnlineOffer[] } | null,
  { id?: string; body: FormData },
  { rejectValue: string }
>("offers/online", (input, thunkApi) =>
  writeThen(
    () => (input.id ? updateOnlineOffer(input.id, input.body) : createOnlineOffer(input.body)),
    () => listOnlineOffers(),
    "Could not save the coupon",
    thunkApi.rejectWithValue,
  ),
);

export function bindOffers(builder: ActionReducerMapBuilder<OffersState>) {
  builder
    .addCase(loadOffers.pending, (state) => beginList(state.list))
    .addCase(loadOffers.fulfilled, (state, action) => succeed(state.list, action.payload))
    .addCase(loadOffers.rejected, (state, action) => {
      fail(state.list, rejectedText(action.payload, "Could not load offers"));
    })
    .addCase(loadOnlineOffers.pending, (state) => beginList(state.online))
    .addCase(loadOnlineOffers.fulfilled, (state, action) => succeed(state.online, action.payload))
    .addCase(loadOnlineOffers.rejected, (state, action) => {
      fail(state.online, rejectedText(action.payload, "Could not load online offers"));
    })
    .addCase(createOfferRequest.pending, (state) => beginTask(state.save))
    .addCase(updateOfferRequest.pending, (state) => beginTask(state.save))
    .addCase(createOfferRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(updateOfferRequest.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(createOfferRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save the offer"));
    })
    .addCase(updateOfferRequest.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save the offer"));
    })
    .addCase(deleteOfferRequest.pending, (state) => beginTask(state.remove))
    .addCase(deleteOfferRequest.fulfilled, (state, action) => {
      succeedTask(state.remove);
      if (action.payload) succeed(state.list, action.payload);
    })
    .addCase(deleteOfferRequest.rejected, (state, action) => {
      fail(state.remove, rejectedText(action.payload, "Could not delete the offer"));
    })
    .addCase(saveOnlineOffer.pending, (state) => beginTask(state.save))
    .addCase(saveOnlineOffer.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (action.payload) succeed(state.online, action.payload);
    })
    .addCase(saveOnlineOffer.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save the coupon"));
    });
}
