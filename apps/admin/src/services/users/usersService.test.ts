import { afterEach, describe, expect, it, vi } from "vitest";
import { json, serve } from "../../../test-page";
import { usersService } from "./usersService";

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("usersService", () => {
  it("asks for a page of the list and leaves empty filters out", async () => {
    const calls = serve(() => json({ rows: [], page: 1, size: 25, total: 0 }));
    await usersService.list({ state: "", role: "admin", page: 1, size: 25 });
    expect(calls).toEqual([["GET /staff?role=admin&page=1&size=25"]]);
  });

  it("reads the number of a request to add an admin with a reason", async () => {
    const calls = serve(() => json({ value: "+919800000001" }));
    await expect(usersService.requestNumber("r-1", "Call")).resolves.toBe("+919800000001");
    expect(calls).toEqual([["POST /staff/requests/r-1/phone", { reason: "Call" }]]);
  });

  it("rejects with the problem detail", async () => {
    serve(() => json({ detail: "Could not load staff" }, 403));
    await expect(usersService.person("1")).rejects.toMatchObject({
      detail: "Could not load staff",
      status: 403,
    });
  });
});
