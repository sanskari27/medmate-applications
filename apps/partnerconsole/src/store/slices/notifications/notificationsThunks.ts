import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type { PharmacyNotice } from "@/libs/utils/notificationUtils";
import { beginList, fail, rejectedText, succeed } from "@/libs/types/asyncState";
import { attempt } from "@/store/attempt";
import * as api from "@/services/notifications";
import type { NotificationsState } from "./notificationsSlice";

export const loadNotifications = createAsyncThunk<PharmacyNotice[], void, { rejectValue: string }>(
  "notifications/loadNotifications",
  (_void, thunkApi) =>
    attempt(
      async () => (await api.listNotifications()).notifications,
      "Could not load notifications",
      thunkApi.rejectWithValue,
    ),
);

export const clearNotificationRequest = createAsyncThunk<string, string, { rejectValue: string }>(
  "notifications/clearNotification",
  (id, thunkApi) =>
    attempt(
      async () => {
        await api.clearNotification(id);
        return id;
      },
      "Could not clear notification",
      thunkApi.rejectWithValue,
    ),
);

export const clearAllNotificationsRequest = createAsyncThunk<null, void, { rejectValue: string }>(
  "notifications/clearAllNotifications",
  (_void, thunkApi) =>
    attempt(
      async () => {
        await api.clearAllNotifications();
        return null;
      },
      "Could not clear notifications",
      thunkApi.rejectWithValue,
    ),
);

export function bindNotifications(builder: ActionReducerMapBuilder<NotificationsState>) {
  builder
    .addCase(loadNotifications.pending, (state) => {
      beginList(state.inbox);
    })
    .addCase(loadNotifications.fulfilled, (state, action) => {
      succeed(state.inbox, action.payload);
    })
    .addCase(loadNotifications.rejected, (state, action) => {
      fail(state.inbox, rejectedText(action.payload, "Could not load notifications"));
    })
    .addCase(clearNotificationRequest.fulfilled, (state, action) => {
      const rows = state.inbox.data ?? [];
      state.inbox.data = rows.filter((row) => row.id !== action.payload);
    })
    .addCase(clearAllNotificationsRequest.fulfilled, (state) => {
      state.inbox.data = [];
    });
}
