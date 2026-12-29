import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { teamChatInitialState } from "./teamChatTypes";
import {
  fetchChatMessages,
  fetchChatPeople,
  fetchChatSearch,
  fetchChatThreads,
} from "./teamChatThunks";

const slice = createSlice({
  name: "teamChat",
  initialState: teamChatInitialState,
  reducers: {
    chatTick(state) {
      state.tick += 1;
    },
    clearChatHits(state) {
      state.hits = { data: null, status: "idle", error: null };
    },
  },
  extraReducers: (builder) => {
    bindAsync(builder, fetchChatPeople, (state) => state.people, "Could not load Team Chat");
    bindAsync(builder, fetchChatThreads, (state) => state.threads, "Could not load Team Chat");
    bindAsync(builder, fetchChatMessages, (state) => state.messages, "Could not load this chat");
    bindAsync(builder, fetchChatSearch, (state) => state.hits, "Could not search Team Chat");
  },
});

export const { chatTick, clearChatHits } = slice.actions;
export const teamChatReducer = slice.reducer;
