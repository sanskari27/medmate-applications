import type { AuthState } from "./authTypes";

type Tree = { auth: AuthState };

export function selectAuth(state: Tree): AuthState {
  return state.auth;
}

export function selectSession(state: Tree) {
  return state.auth.session;
}
