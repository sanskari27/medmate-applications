import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { LeadStatus } from "@/libs/utils/leads/model";
import { leadsService, type LeadQuery } from "@/services/leads";
import { loadThunk } from "@/store/loadThunk";

export const fetchLeads = loadThunk(
  "leads/fetchList",
  (query: LeadQuery) => leadsService.list(query),
  "Could not load leads",
);
export const fetchLead = loadThunk(
  "leads/fetchOne",
  (id: string) => leadsService.detail(id),
  "Could not open this lead",
);
export const markLead = createAsyncThunk(
  "leads/mark",
  async (arg: { id: string; status: LeadStatus }, { rejectWithValue }) => {
    try {
      return await leadsService.mark(arg.id, arg.status);
    } catch (error) {
      return rejectWithValue(problemMessage(error, "Could not update this lead"));
    }
  },
);
