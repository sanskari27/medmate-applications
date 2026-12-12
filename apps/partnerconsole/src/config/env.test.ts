import { afterEach, describe, expect, it, vi } from "vitest";
import { API_PRODUCTION_ORIGIN } from "@/libs/constants";
import { apiBaseUrl } from "./env";

afterEach(() => {
  (import.meta.env as { DEV: boolean }).DEV = true;
  vi.unstubAllEnvs();
});

describe("apiBaseUrl", () => {
  it("uses the vitest server when no origin is configured", () => {
    vi.stubEnv("VITE_API_BASE_URL", "");
    expect(apiBaseUrl()).toBe("http://127.0.0.1:8080");
  });

  it("strips a trailing slash from a configured origin", () => {
    vi.stubEnv("VITE_API_BASE_URL", "https://api.example/");
    expect(apiBaseUrl()).toBe("https://api.example");
  });

  it("keeps a configured origin that has no trailing slash", () => {
    vi.stubEnv("VITE_API_BASE_URL", "https://api.example");
    expect(apiBaseUrl()).toBe("https://api.example");
  });

  it("uses the dev proxy when this is not a test run", () => {
    vi.stubEnv("VITEST", "");
    expect(apiBaseUrl()).toBe("");
  });

  it("uses the production origin outside dev and tests", () => {
    (import.meta.env as { DEV: boolean }).DEV = false;
    vi.stubEnv("VITEST", "");
    vi.stubEnv("VITE_API_BASE_URL", "");
    expect(apiBaseUrl()).toBe(API_PRODUCTION_ORIGIN);
  });
});
