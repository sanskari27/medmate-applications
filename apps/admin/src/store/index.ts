import { combineReducers, configureStore } from "@reduxjs/toolkit";
import { AUTH_SESSION_CLEARED } from "@/libs/constants";
import { injectStore } from "@/services/api";
import { readPersistedAuth } from "@/services/storage";
import { dropLateAnswers } from "./dropLateAnswers";
import { accountReducer } from "./slices/account";
import { approvalsReducer } from "./slices/approvals";
import { appSectionsReducer } from "./slices/appSections";
import { auditReducer } from "./slices/audit";
import { authReducer } from "./slices/auth/authSlice";
import { authInitialState } from "./slices/auth/authTypes";
import { catalogReducer } from "./slices/catalog";
import { couponsReducer } from "./slices/coupons";
import { leadsReducer } from "./slices/leads";
import { medicineRequestsReducer } from "./slices/medicineRequests";
import { messagesReducer } from "./slices/messages";
import { orderPrescriptionsReducer } from "./slices/orderPrescriptions";
import { ordersReducer } from "./slices/orders";
import { payoutsReducer } from "./slices/payouts";
import { pharmaciesReducer } from "./slices/pharmacies";
import { prepReducer } from "./slices/prep";
import { prescriptionsReducer } from "./slices/prescriptions";
import { queuesReducer } from "./slices/queues/queuesSlice";
import { reviewsReducer } from "./slices/reviews";
import { riderCashReducer } from "./slices/riderCash";
import { ridersReducer } from "./slices/riders";
import { roleGuideReducer } from "./slices/roleGuide";
import { supportReducer } from "./slices/support/supportSlice";
import { teamChatReducer } from "./slices/team-chat/teamChatSlice";
import { usersReducer } from "./slices/users";

const slices = combineReducers({
  account: accountReducer,
  approvals: approvalsReducer,
  audit: auditReducer,
  messages: messagesReducer,
  auth: authReducer,
  pharmacies: pharmaciesReducer,
  queues: queuesReducer,
  reviews: reviewsReducer,
  riders: ridersReducer,
  riderCash: riderCashReducer,
  payouts: payoutsReducer,
  orders: ordersReducer,
  orderPrescriptions: orderPrescriptionsReducer,
  prescriptions: prescriptionsReducer,
  medicineRequests: medicineRequestsReducer,
  leads: leadsReducer,
  catalog: catalogReducer,
  appSections: appSectionsReducer,
  coupons: couponsReducer,
  prep: prepReducer,
  users: usersReducer,
  roleGuide: roleGuideReducer,
  support: supportReducer,
  teamChat: teamChatReducer,
});

/** Nothing that one person has loaded stays for the next one who signs in at this browser. */
export const rootReducer: typeof slices = (state, action) =>
  slices(action.type === AUTH_SESSION_CLEARED ? undefined : state, action);

export function createAppStore() {
  const saved = readPersistedAuth();
  const store = configureStore({
    reducer: rootReducer,
    middleware: (defaults) => defaults().concat(dropLateAnswers),
    preloadedState: saved
      ? {
          auth: {
            ...authInitialState,
            session: saved.session,
            pinReset: saved.pinReset,
          },
        }
      : undefined,
  });
  injectStore(store);
  return store;
}

export const store = createAppStore();

export type AppStore = ReturnType<typeof createAppStore>;
export type RootState = ReturnType<AppStore["getState"]>;
export type AppDispatch = AppStore["dispatch"];

export { useAppDispatch, useAppSelector } from "./hooks";
