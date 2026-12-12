import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { RiderStatus, RiderWorkRates } from "@/libs/utils/riders/model";
import { ridersService, type ReviewBody } from "@/services/riders";
import { loadThunk } from "@/store/loadThunk";
import type { RidersState } from "./ridersTypes";

export const fetchRiders = loadThunk(
  "riders/fetchRiders",
  (query: { page: number; size: number; status?: RiderStatus }) => ridersService.listRiders(query),
  "Could not load riders",
);

export const fetchRider = loadThunk(
  "riders/fetchRider",
  (accountId: string) => ridersService.riderDetail(accountId),
  "Could not open this rider",
);

export const fetchWorkRates = loadThunk(
  "riders/fetchWorkRates",
  (_unused: void) => ridersService.workRates(),
  "Rates could not be loaded",
);

export const reviewRider = createAsyncThunk(
  "riders/review",
  async (arg: { accountId: string; body: ReviewBody }, api) => {
    try {
      const reviewed = await ridersService.reviewRider(arg.accountId, arg.body);
      const args = (api.getState() as { riders: RidersState }).riders.listArgs;
      if (args) await api.dispatch(fetchRiders(args));
      await api.dispatch(fetchRider(arg.accountId));
      return reviewed;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save this decision"));
    }
  },
);

export const saveWorkRates = loadThunk(
  "riders/saveWorkRates",
  (body: RiderWorkRates) => ridersService.saveWorkRates(body),
  "Rates could not be saved",
);

export const readRiderFile = loadThunk(
  "riders/readFile",
  (url: string) => ridersService.readFile(url),
  "Could not open this file",
);
