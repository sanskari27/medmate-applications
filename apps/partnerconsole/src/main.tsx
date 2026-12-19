import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "@/App";
import { store } from "@/store";
import { clearSession, persistBillingDraft, writePersistedAuth } from "@/services/storage";
import "@/libs/styles/globals.css";

store.subscribe(() => {
  const { session, pinReset } = store.getState().auth;
  if (session) writePersistedAuth({ session, pinReset });
  else clearSession();
  persistBillingDraft(session?.account.id ?? null, store.getState().billing);
});

const root = document.getElementById("root");
if (!root) throw new Error("root missing");

createRoot(root).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
