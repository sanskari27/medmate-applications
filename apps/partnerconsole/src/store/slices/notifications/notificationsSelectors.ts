import { createSelector } from "@reduxjs/toolkit";
import type { PharmacyNotice } from "@/libs/utils/notificationUtils";
import type { NotificationsState } from "./notificationsSlice";

const empty: PharmacyNotice[] = [];

const selectInbox = (state: { notifications: NotificationsState }) => state.notifications.inbox;

export const selectNotifications = createSelector(selectInbox, (inbox) => inbox.data ?? empty);

export const selectNotificationCount = createSelector(selectNotifications, (rows) => rows.length);
