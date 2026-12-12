import { afterEach, describe, expect, it, vi } from "vitest";
import { apiBase } from "./env";

describe("apiBase", () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it("stays relative while the dev server proxies /auth", () => {
    expect(apiBase()).toBe("");
  });

  it("uses the configured base once the dev server is not proxying", () => {
    vi.stubEnv("DEV", "");
    vi.stubEnv("VITE_API_BASE_URL", "https://clinic.example/");
    expect(apiBase()).toBe("https://clinic.example");
    vi.stubEnv("VITE_API_BASE_URL", "https://clinic.example");
    expect(apiBase()).toBe("https://clinic.example");
  });

  it("stays empty when no base url is configured", () => {
    vi.stubEnv("DEV", "");
    const previous = import.meta.env.VITE_API_BASE_URL;
    Reflect.deleteProperty(import.meta.env, "VITE_API_BASE_URL");
    try {
      expect(apiBase()).toBe("");
    } finally {
      if (typeof previous === "string") vi.stubEnv("VITE_API_BASE_URL", previous);
    }
  });
});
