import { configureStore } from "@reduxjs/toolkit";
import { injectStore } from "@/services/http";
import { readPersistedAuth } from "@/services/storage";
import { initialAuthState } from "./slices/auth/authSlice";
import { rootReducer } from "./rootReducer";

export function createAppStore() {
  const saved = readPersistedAuth();
  const store = configureStore({
    reducer: rootReducer,
    preloadedState: saved
      ? { auth: { ...initialAuthState, session: saved.session, pinReset: saved.pinReset } }
      : undefined,
    middleware: (getDefaultMiddleware) =>
      getDefaultMiddleware({
        // shortcut: FormData args and photo blobs are thunk payloads, drop this when those calls return plain JSON.
        serializableCheck: false,
      }),
  });
  injectStore({
    getState: () => store.getState(),
    dispatch: (action) => {
      store.dispatch(action);
    },
  });
  return store;
}

export const store = createAppStore();
export type RootState = ReturnType<typeof rootReducer>;
export type AppStore = ReturnType<typeof createAppStore>;
export type AppDispatch = AppStore["dispatch"];
