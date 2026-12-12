import { afterEach, describe, expect, it, vi } from "vitest";
import { appSectionsService } from "./appSectionsService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("appSectionsService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ sections: [] })),
    );
    await expect(appSectionsService.list()).resolves.toEqual({ sections: [] });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load sections" }, 403)),
    );
    await expect(appSectionsService.list()).rejects.toMatchObject({
      detail: "Could not load sections",
      status: 403,
    });
  });

  it("saves a new section, updates one, and deletes", async () => {
    const methods: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        methods.push(next.method);
        return json({ section: { id: "s1" }, categories: [] });
      }),
    );
    const body = new FormData();
    await appSectionsService.categories();
    await appSectionsService.save(body);
    await appSectionsService.save(body, "s1");
    await appSectionsService.remove("s1");
    expect(methods).toEqual(["GET", "POST", "PUT", "DELETE"]);
  });
});
