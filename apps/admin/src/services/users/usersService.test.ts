import { afterEach, describe, expect, it, vi } from "vitest";
import { usersService } from "./usersService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("usersService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json([])),
    );
    await expect(usersService.list()).resolves.toEqual([]);
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load staff" }, 403)),
    );
    await expect(usersService.list()).rejects.toMatchObject({
      detail: "Could not load staff",
      status: 403,
    });
  });
});
