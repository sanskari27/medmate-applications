import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { fetchChannels } from "./messagesThunks";
import { messagesInitialState } from "./messagesTypes";

const slice = createSlice({
  name: "messages",
  initialState: messagesInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchChannels, (state) => state.channels, "Could not load the channels");
  },
});

export const messagesReducer = slice.reducer;
