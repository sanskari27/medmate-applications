import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { RiderFilter, RiderWorkRates } from "@/libs/utils/riders/model";
import { ridersService, type ReviewBody } from "@/services/riders";
import { loadThunk } from "@/store/loadThunk";
import { reloadRecord } from "@/store/reloadRecord";
import { selectRider } from "./ridersSelectors";
import type { RidersState } from "./ridersTypes";

export const fetchRiders = loadThunk(
  "riders/fetchRiders",
  (query: { page: number; size: number; status?: RiderFilter }) => ridersService.listRiders(query),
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
      await api.dispatch(reloadRecord(fetchRider, selectRider, arg.accountId));
      return reviewed;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save this decision"));
    }
  },
);

export const askForRates = createAsyncThunk(
  "riders/askForRates",
  async (body: RiderWorkRates & { reason: string }, api) => {
    try {
      return await ridersService.askForRates(body);
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not send this for approval"));
    } finally {
      await api.dispatch(fetchWorkRates());
    }
  },
);

export const decideBankChange = createAsyncThunk(
  "riders/decideBankChange",
  async (
    arg: { accountId: string; changeId: string; decision: "confirm" | "refuse"; reason: string },
    api,
  ) => {
    try {
      await ridersService.decideBankChange(arg.accountId, arg.changeId, arg.decision, arg.reason);
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save this decision"));
    } finally {
      // Also after a refusal, because somebody else has then often decided it.
      await api.dispatch(reloadRecord(fetchRider, selectRider, arg.accountId));
    }
  },
);

export const readRiderFile = loadThunk(
  "riders/readFile",
  (url: string) => ridersService.readFile(url),
  "Could not open this file",
);
