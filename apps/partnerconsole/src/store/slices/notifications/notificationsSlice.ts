import { createSlice, type PayloadAction } from "@reduxjs/toolkit";
import type { PharmacyNotice } from "@/libs/utils/notificationUtils";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindNotifications } from "./notificationsThunks";

export type NotificationsState = {
  inbox: AsyncState<PharmacyNotice[]>;
};

const initialState: NotificationsState = {
  inbox: idle(),
};

const slice = createSlice({
  name: "notifications",
  initialState,
  reducers: {
    noticeReceived(state, action: PayloadAction<PharmacyNotice>) {
      const rows = state.inbox.data ?? [];
      if (rows.some((row) => row.id === action.payload.id)) return;
      state.inbox.data = [action.payload, ...rows];
      state.inbox.status = "succeeded";
    },
    noticesCleared(state, action: PayloadAction<{ ids: string[]; all: boolean }>) {
      const rows = state.inbox.data ?? [];
      state.inbox.data = action.payload.all
        ? []
        : rows.filter((row) => !action.payload.ids.includes(row.id));
    },
    inboxReset(state) {
      state.inbox = idle();
    },
  },
  extraReducers: (builder) => bindNotifications(builder),
});

export const { noticeReceived, noticesCleared, inboxReset } = slice.actions;
export const notificationsReducer = slice.reducer;
