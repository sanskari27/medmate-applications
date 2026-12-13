import { afterEach, describe, expect, it, vi } from "vitest";
import { supportSocketUrl } from "./supportSocket";

afterEach(() => {
  (import.meta.env as { DEV: boolean }).DEV = true;
  vi.unstubAllEnvs();
});

describe("supportSocketUrl", () => {
  it("targets the support stream on the configured origin", () => {
    expect(supportSocketUrl()).toBe("ws://127.0.0.1:8080/support/stream");
    expect(supportSocketUrl("access")).toBe(
      "ws://127.0.0.1:8080/support/stream?accessToken=access",
    );
    vi.stubEnv("VITE_API_BASE_URL", "https://api.example");
    expect(supportSocketUrl()).toBe("wss://api.example/support/stream");
    vi.stubEnv("VITE_API_BASE_URL", "ws://sockets.example");
    expect(supportSocketUrl()).toBe("ws://sockets.example/support/stream");
  });

  it("uses the page protocol when the api origin is empty", () => {
    vi.stubEnv("VITEST", "");
    expect(supportSocketUrl()).toBe(`ws://${window.location.host}/support/stream`);
    vi.stubGlobal("location", { protocol: "https:", host: "pharmacy.test" });
    expect(supportSocketUrl()).toBe("wss://pharmacy.test/support/stream");
  });
});
