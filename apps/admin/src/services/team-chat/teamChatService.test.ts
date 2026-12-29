import { afterEach, describe, expect, it, vi } from "vitest";
import { teamChatService } from "./teamChatService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("teamChatService", () => {
  it("calls each Team Chat route", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const request = input instanceof Request ? input : new Request(input);
        urls.push(`${request.method} ${new URL(request.url).pathname}`);
        if (request.url.includes("/file")) {
          return new Response(new Blob(["x"]), {
            headers: { "content-type": "application/octet-stream" },
          });
        }
        return json([]);
      }),
    );
    await teamChatService.people();
    await teamChatService.threads();
    await teamChatService.direct("a");
    await teamChatService.group("Night", ["a"]);
    await teamChatService.addMember("t", "a");
    await teamChatService.removeMember("t", "a");
    await teamChatService.messages("t");
    await teamChatService.send("t", "hi");
    await teamChatService.send("t", "hi", new File(["x"], "a.txt"));
    await teamChatService.file("m");
    await teamChatService.edit("m", "hello");
    await teamChatService.remove("m");
    await teamChatService.read("t");
    await teamChatService.search("hi");
    expect(urls).toContain("GET /api/v1/team-chat/people");
    expect(urls).toContain("POST /api/v1/team-chat/threads/t/messages");
  });
});
