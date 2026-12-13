import { afterEach, describe, expect, it, vi } from "vitest";
import { supportService } from "./supportService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("supportService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json([])),
    );
    await expect(supportService.faqs()).resolves.toEqual([]);
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load support" }, 403)),
    );
    await expect(supportService.faqs()).rejects.toMatchObject({
      detail: "Could not load support",
      status: 403,
    });
  });

  it("reorders FAQs", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        urls.push(next.url);
        return json([]);
      }),
    );
    await supportService.reorderFaqs(["a", "b"]);
    expect(urls[0]).toContain("/api/v1/support/faqs/order");
    await supportService.messageImage("m1");
    expect(urls[1]).toContain("/api/v1/support/messages/m1/image");
  });
});
