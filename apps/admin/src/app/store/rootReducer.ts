import { combineReducers } from "@reduxjs/toolkit";
import { appSectionsApi } from "@/features/appSections";
import { authApi, authReducer } from "@/features/authentication";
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

export const rootReducer = combineReducers({
  auth: authReducer,
  [authApi.reducerPath]: authApi.reducer,
  [reviewsApi.reducerPath]: reviewsApi.reducer,
  [ridersApi.reducerPath]: ridersApi.reducer,
  [pharmaciesApi.reducerPath]: pharmaciesApi.reducer,
  [supportApi.reducerPath]: supportApi.reducer,
  [leadsApi.reducerPath]: leadsApi.reducer,
  [catalogApi.reducerPath]: catalogApi.reducer,
  [appSectionsApi.reducerPath]: appSectionsApi.reducer,
  [couponsApi.reducerPath]: couponsApi.reducer,
  [prepApi.reducerPath]: prepApi.reducer,
  [prescriptionsApi.reducerPath]: prescriptionsApi.reducer,
  [orderPrescriptionsApi.reducerPath]: orderPrescriptionsApi.reducer,
  [ordersApi.reducerPath]: ordersApi.reducer,
  [medicineRequestsApi.reducerPath]: medicineRequestsApi.reducer,
  [usersApi.reducerPath]: usersApi.reducer,
});
