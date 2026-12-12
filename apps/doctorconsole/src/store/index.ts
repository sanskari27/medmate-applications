import { configureStore } from "@reduxjs/toolkit";
import { readSession, type Session } from "@/services/auth";
import { authReducer, initialAuthState } from "./slices/auth";

export function createAppStore(session: Session | null = readSession()) {
  return configureStore({
    reducer: { auth: authReducer },
    preloadedState: { auth: initialAuthState(session) },
  });
}

export const store = createAppStore();

export type AppStore = ReturnType<typeof createAppStore>;
export type RootState = ReturnType<AppStore["getState"]>;
export type AppDispatch = AppStore["dispatch"];
