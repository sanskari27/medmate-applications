import { afterEach, describe, expect, it, vi } from "vitest";
import { apiBaseUrl } from "@/services/api";
import { teamChatSocketUrl } from "./teamChatSocket";

vi.mock("@/services/api", () => ({
  apiBaseUrl: vi.fn(() => ""),
}));

afterEach(() => {
  vi.unstubAllGlobals();
  vi.mocked(apiBaseUrl).mockReset();
  vi.mocked(apiBaseUrl).mockReturnValue("");
});

describe("teamChatSocketUrl", () => {
  it("uses the page host when the api base is empty", () => {
    expect(teamChatSocketUrl()).toBe(
      `${location.protocol === "https:" ? "wss:" : "ws:"}//${location.host}/team-chat/stream`,
    );
  });

  it("rewrites an https api origin to a wss stream", () => {
    vi.mocked(apiBaseUrl).mockReturnValue("https://api.example.com/old?x=1#hash");
    expect(teamChatSocketUrl()).toBe("wss://api.example.com/team-chat/stream");
  });

  it("rewrites an http api origin to a ws stream", () => {
    vi.mocked(apiBaseUrl).mockReturnValue("http://127.0.0.1:8080");
    expect(teamChatSocketUrl()).toBe("ws://127.0.0.1:8080/team-chat/stream");
  });

  it("uses wss when the page is https and the api base is empty", () => {
    vi.stubGlobal("location", { protocol: "https:", host: "admin.example" });
    expect(teamChatSocketUrl()).toBe("wss://admin.example/team-chat/stream");
  });
});
