import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { CodedReason } from "@/libs/types/approvals";
import type { OwnerQuery } from "@/libs/types/pharmacy";
import { pharmaciesService, type OwnerPage } from "@/services/pharmacies";
import { loadThunk } from "@/store/loadThunk";

export const fetchOwners = loadThunk(
  "pharmacies/fetchOwners",
  // The server always sends a page. The bare list in OwnerList is an older shape.
  (query: OwnerQuery) => pharmaciesService.listOwners(query) as Promise<OwnerPage>,
  "Could not load pharmacy owners",
);

export const fetchOwner = createAsyncThunk(
  "pharmacies/fetchOwner",
  async (id: string, { rejectWithValue }) => {
    try {
      return await pharmaciesService.ownerDetail(id);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not open this pharmacy"));
    }
  },
);

export const fetchFleet = createAsyncThunk(
  "pharmacies/fetchFleet",
  async (_, { rejectWithValue }) => {
    try {
      return await pharmaciesService.fleet();
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not load pharmacies"));
    }
  },
);

export const fetchInsights = createAsyncThunk(
  "pharmacies/fetchInsights",
  async (query: { id: string; range: string }, { rejectWithValue }) => {
    try {
      return await pharmaciesService.insights(query.id, query.range);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not load pharmacy activity"));
    }
  },
);

export const requestBlock = createAsyncThunk(
  "pharmacies/requestBlock",
  async (body: { id: string; reason: CodedReason }, { rejectWithValue }) => {
    try {
      return await pharmaciesService.requestBlock(body.id, body.reason);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not update this block"));
    }
  },
);

export const decideBlock = createAsyncThunk(
  "pharmacies/decideBlock",
  async (
    body: { id: string; requestId: string; decision: "approve" | "reject" },
    { rejectWithValue },
  ) => {
    try {
      return await pharmaciesService.decideBlock(body.id, body.requestId, body.decision);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not update this block"));
    }
  },
);

export const blockOwner = createAsyncThunk(
  "pharmacies/blockOwner",
  async (body: { id: string; reason: CodedReason }, { rejectWithValue }) => {
    try {
      return await pharmaciesService.blockOwner(body.id, body.reason);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not update this block"));
    }
  },
);

export const unblockOwner = createAsyncThunk(
  "pharmacies/unblockOwner",
  async (body: { id: string; reason: string }, { rejectWithValue }) => {
    try {
      return await pharmaciesService.unblockOwner(body.id, body.reason);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not update this block"));
    }
  },
);

export const readPharmacyDocument = createAsyncThunk(
  "pharmacies/readDocument",
  async (url: string, { rejectWithValue }) => {
    try {
      return await pharmaciesService.readDocument(url);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not open this file"));
    }
  },
);
