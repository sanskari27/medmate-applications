import { describe, expect, it } from "vitest";
import { authInitialState } from "./authTypes";
import { selectAuth, selectSession } from "./authSelectors";

describe("auth selectors", () => {
  it("reads the auth state and the session", () => {
    const session = { accessToken: "access" };
    const state = { auth: { ...authInitialState, session } };
    expect(selectAuth(state as never)).toBe(state.auth);
    expect(selectSession(state as never)).toBe(session);
    expect(selectSession({ auth: authInitialState })).toBeNull();
  });
});
