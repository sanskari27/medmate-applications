import { configureStore } from "@reduxjs/toolkit";
import { appSectionsApi } from "@/features/appSections";
import { authApi } from "@/features/authentication";
import { catalogApi } from "@/features/catalog";
import { couponsApi } from "@/features/coupons";
import { leadsApi } from "@/features/leads";
import { pharmaciesApi } from "@/features/pharmacies";
import { prepApi } from "@/features/prep";
import { orderPrescriptionsApi } from "@/features/order-prescriptions";
import { ordersApi } from "@/features/orders";
import { prescriptionsApi } from "@/features/prescriptions";
import { medicineRequestsApi } from "@/features/requests";
import { reviewsApi } from "@/features/reviews";
import { ridersApi } from "@/features/riders";
import { supportApi } from "@/features/support";
import { usersApi } from "@/features/users";
import { readPersistedAuth } from "@/services/storage";
import { rootReducer } from "./rootReducer";

export function createAppStore() {
  const saved = readPersistedAuth();
  return configureStore({
    reducer: rootReducer,
    preloadedState: saved
      ? {
          auth: {
            session: saved.session,
            pinReset: saved.pinReset,
          },
        }
      : undefined,
    middleware: (getDefaultMiddleware) =>
      getDefaultMiddleware().concat(
        authApi.middleware,
        reviewsApi.middleware,
        ridersApi.middleware,
        pharmaciesApi.middleware,
        supportApi.middleware,
        leadsApi.middleware,
        catalogApi.middleware,
        appSectionsApi.middleware,
        couponsApi.middleware,
        prepApi.middleware,
        prescriptionsApi.middleware,
        orderPrescriptionsApi.middleware,
        ordersApi.middleware,
        medicineRequestsApi.middleware,
        usersApi.middleware,
      ),
  });
}

export const store = createAppStore();

export type AppStore = ReturnType<typeof createAppStore>;
export type RootState = ReturnType<AppStore["getState"]>;
export type AppDispatch = AppStore["dispatch"];
