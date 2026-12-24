import { afterEach, describe, expect, it, vi } from "vitest";
import { RequestError } from "@/services/api";
import { pharmaciesService } from "./pharmaciesService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("pharmaciesService", () => {
  it("loads pharmacy owners", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ owners: [], page: 1, size: 25, total: 0 })),
    );
    await expect(pharmaciesService.listOwners({ page: 1, size: 25 })).resolves.toEqual({
      owners: [],
      page: 1,
      size: 25,
      total: 0,
    });
  });

  it("reads the fleet figures", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ outlets: [] })),
    );
    await expect(pharmaciesService.fleet()).resolves.toEqual({ outlets: [] });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Pharmacy owners are not available" }, 403)),
    );
    await expect(pharmaciesService.listOwners({ page: 1, size: 25 })).rejects.toMatchObject({
      detail: "Pharmacy owners are not available",
      status: 403,
    } as RequestError);
  });
});
