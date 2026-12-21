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

  it("saves a new section, updates one, and does not delete", async () => {
    const methods: string[] = [];
    const urls: string[] = [];
    const bodies: unknown[] = [];
    const types: Array<string | null> = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        methods.push(next.method);
        urls.push(next.url);
        if (next.method === "POST" || next.method === "PUT") {
          types.push(next.headers.get("content-type"));
          bodies.push(JSON.parse(await next.text()));
        }
        return json({ section: { id: "s1" }, categories: [] });
      }),
    );
    const body = {
      title: "Seasonal",
      position: 1,
      published: false,
      categories: [{ name: "Pain", images: ["https://cdn.example/a.png"] }],
    };
    await appSectionsService.categories("pain");
    expect(urls[0]).toContain("/api/v1/catalog/categories");
    expect(urls[0]).toContain("q=pain");
    await appSectionsService.save(body);
    await appSectionsService.save(body, "s1");
    expect(methods).toEqual(["GET", "POST", "PUT"]);
    expect(methods).not.toContain("DELETE");
    expect(urls[1]).toContain("/api/v1/app-sections");
    expect(urls[2]).toContain("/api/v1/app-sections/s1");
    expect(types).toEqual(["application/json", "application/json"]);
    expect(bodies).toEqual([body, body]);
  });
});
