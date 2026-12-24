import type { Middleware } from "@reduxjs/toolkit";
import { AUTH_SESSION_CLEARED } from "@/libs/constants";

type ThunkAction = { type: string; meta?: { requestId?: string; requestStatus?: string } };

/**
 * An answer to a question from before the sign-out belongs to nobody. It never reaches a slice, so
 * no slice has to check this itself. The caller of the thunk still gets it.
 */
export const dropLateAnswers: Middleware = () => {
  const asked = new Set<string>();
  const late = new Set<string>();
  return (next) => (action) => {
    const { type, meta } = action as ThunkAction;
    if (type === AUTH_SESSION_CLEARED) {
      asked.forEach((id) => late.add(id));
      asked.clear();
    }
    if (meta?.requestId) {
      if (meta.requestStatus === "pending") asked.add(meta.requestId);
      else asked.delete(meta.requestId);
      if (late.delete(meta.requestId)) return action;
    }
    return next(action);
  };
};
