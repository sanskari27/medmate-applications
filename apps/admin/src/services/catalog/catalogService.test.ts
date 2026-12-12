import { afterEach, describe, expect, it, vi } from "vitest";
import { catalogService } from "./catalogService";

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("catalogService", () => {
  it("returns the server payload", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          drug: { items: [], page: 1, size: 25, total: 0 },
          fmcg: { items: [], page: 1, size: 25, total: 0 },
        }),
      ),
    );
    await expect(
      catalogService.list({
        page: 1,
        size: 25,
        kind: "",
        q: "",
        displayName: "",
        prescription: "",
        form: "",
        medicineType: "",
        fmcgType: "",
        marketer: "",
      }),
    ).resolves.toEqual({
      drug: { items: [], page: 1, size: 25, total: 0 },
      fmcg: { items: [], page: 1, size: 25, total: 0 },
    });
  });

  it("rejects with the problem detail", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ detail: "Could not load the catalog" }, 403)),
    );
    await expect(
      catalogService.list({
        page: 1,
        size: 25,
        kind: "",
        q: "",
        displayName: "",
        prescription: "",
        form: "",
        medicineType: "",
        fmcgType: "",
        marketer: "",
      }),
    ).rejects.toMatchObject({ detail: "Could not load the catalog", status: 403 });
  });

  it("sends filled filters and saves a drug or an fmcg product", async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const next = input instanceof Request ? input : new Request(input);
        urls.push(`${next.method} ${next.url}`);
        return json({ drug: [], fmcg: [] });
      }),
    );
    await catalogService.list({
      page: 2,
      size: 10,
      kind: "drug",
      q: "  para  ",
      displayName: "missing",
      prescription: "yes",
      form: " tablet ",
      medicineType: " otc ",
      fmcgType: " soap ",
      marketer: " ada ",
    });
    await catalogService.readProduct("a/b");
    await catalogService.saveProduct("drug", { productId: "d1" }, "d1");
    await catalogService.saveProduct("fmcg", { productId: "f1" });
    expect(urls[0]).toContain("kind=drug");
    expect(urls[0]).toContain("q=para");
    expect(urls[1]).toContain("/api/products/a%2Fb");
    expect(urls[2]).toContain("PUT");
    expect(urls[2]).toContain("/catalog/drugs/");
    expect(urls[3]).toContain("POST");
    expect(urls[3]).toContain("/catalog/fmcg");
  });
});
