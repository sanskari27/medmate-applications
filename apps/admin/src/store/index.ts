import { configureStore } from "@reduxjs/toolkit";
import { injectStore } from "@/services/api";
import { readPersistedAuth } from "@/services/storage";
import { appSectionsReducer } from "./slices/appSections";
import { authReducer } from "./slices/auth/authSlice";
import { authInitialState } from "./slices/auth/authTypes";
import { catalogReducer } from "./slices/catalog";
import { couponsReducer } from "./slices/coupons";
import { leadsReducer } from "./slices/leads";
import { medicineRequestsReducer } from "./slices/medicineRequests";
import { orderPrescriptionsReducer } from "./slices/orderPrescriptions";
import { ordersReducer } from "./slices/orders";
import { payoutsReducer } from "./slices/payouts";
import { pharmaciesReducer } from "./slices/pharmacies";
import { prepReducer } from "./slices/prep";
import { prescriptionsReducer } from "./slices/prescriptions";
import { reviewsReducer } from "./slices/reviews";
import { riderCashReducer } from "./slices/riderCash";
import { ridersReducer } from "./slices/riders";
import { supportReducer } from "./slices/support/supportSlice";
import { usersReducer } from "./slices/users";

export function createAppStore() {
  const saved = readPersistedAuth();
  const store = configureStore({
    reducer: {
      auth: authReducer,
      pharmacies: pharmaciesReducer,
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
      support: supportReducer,
    },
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
