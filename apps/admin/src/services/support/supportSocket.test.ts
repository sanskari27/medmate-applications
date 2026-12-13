import { afterEach, describe, expect, it, vi } from "vitest";
import { apiBaseUrl } from "@/services/api";
import { supportSocketUrl } from "./supportSocket";

vi.mock("@/services/api", () => ({
  apiBaseUrl: vi.fn(() => ""),
}));

afterEach(() => {
  vi.unstubAllGlobals();
  vi.mocked(apiBaseUrl).mockReset();
  vi.mocked(apiBaseUrl).mockReturnValue("");
});

describe("supportSocketUrl", () => {
  it("uses the page host when the api base is empty", () => {
    vi.mocked(apiBaseUrl).mockReturnValue("");
    expect(supportSocketUrl()).toBe(
      `${location.protocol === "https:" ? "wss:" : "ws:"}//${location.host}/support/stream`,
    );
  });

  it("rewrites an https api origin to a wss stream", () => {
    vi.mocked(apiBaseUrl).mockReturnValue("https://api.example.com/old?x=1#hash");
    expect(supportSocketUrl()).toBe("wss://api.example.com/support/stream");
  });

  it("rewrites an http api origin to a ws stream", () => {
    vi.mocked(apiBaseUrl).mockReturnValue("http://127.0.0.1:8080");
    expect(supportSocketUrl()).toBe("ws://127.0.0.1:8080/support/stream");
    expect(supportSocketUrl("access")).toBe(
      "ws://127.0.0.1:8080/support/stream?accessToken=access",
    );
  });

  it("uses wss when the page is https and the api base is empty", () => {
    vi.mocked(apiBaseUrl).mockReturnValue("");
    vi.stubGlobal("location", { protocol: "https:", host: "admin.example" });
    expect(supportSocketUrl()).toBe("wss://admin.example/support/stream");
  });
});
