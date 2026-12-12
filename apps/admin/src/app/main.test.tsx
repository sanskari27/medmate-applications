import { beforeEach, describe, expect, it, vi } from "vitest";

const listeners: Array<() => void> = [];
const state = { auth: { session: null as object | null, pinReset: false } };
const writePersistedAuth = vi.fn();
const clearSession = vi.fn();
const render = vi.fn();

vi.mock("@/store", () => ({
  store: {
    subscribe: (listener: () => void) => {
      listeners.push(listener);
      return () => undefined;
    },
    getState: () => state,
  },
}));

vi.mock("@/services/storage", () => ({
  writePersistedAuth: (...args: unknown[]) => writePersistedAuth(...args),
  clearSession: () => clearSession(),
}));

vi.mock("@/app", () => ({
  App: () => null,
}));

vi.mock("react-dom/client", () => ({
  createRoot: () => ({ render }),
}));

vi.mock("@/styles/globals.css", () => ({}));

beforeEach(() => {
  listeners.length = 0;
  writePersistedAuth.mockClear();
  clearSession.mockClear();
  render.mockClear();
  state.auth = { session: null, pinReset: false };
  vi.resetModules();
});

describe("main", () => {
  it("throws when the root element is missing", async () => {
    document.body.innerHTML = "";
    await expect(import("./main")).rejects.toThrow("root missing");
  });

  it("persists a session and clears it when the session is gone", async () => {
    document.body.innerHTML = '<div id="root"></div>';
    await import("./main");
    expect(render).toHaveBeenCalled();
    state.auth = { session: { accessToken: "a" }, pinReset: true };
    listeners.at(-1)?.();
    expect(writePersistedAuth).toHaveBeenCalledWith({
      session: { accessToken: "a" },
      pinReset: true,
    });
    state.auth = { session: null, pinReset: false };
    listeners.at(-1)?.();
    expect(clearSession).toHaveBeenCalled();
  });
});
