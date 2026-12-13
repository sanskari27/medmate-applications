import { afterEach, describe, expect, it, vi } from "vitest";
import { prepService } from "./prepService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("prepService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ lists: [] })),
    );
    await expect(prepService.list()).resolves.toEqual({ lists: [] });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load lists." }, 403)),
    );
    await expect(prepService.list()).rejects.toMatchObject({
      detail: "Could not load lists.",
      status: 403,
    });
  });

  it("renames and deletes a list", async () => {
    const methods: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        methods.push(next.method);
        return json({});
      }),
    );
    await prepService.rename("list-1", "Morning");
    await prepService.remove("list-1");
    expect(methods).toEqual(["PATCH", "DELETE"]);
  });

  it("exports csv with GET", async () => {
    const methods: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        methods.push(next.method);
        return new Response("a,b\n", {
          status: 200,
          headers: { "content-type": "text/csv" },
        });
      }),
    );
    await expect(prepService.exportCsv("list-1")).resolves.toContain("a,b");
    expect(methods).toEqual(["GET"]);
  });
});
