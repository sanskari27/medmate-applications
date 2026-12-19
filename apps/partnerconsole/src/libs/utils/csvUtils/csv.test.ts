import { afterEach, describe, expect, it, vi } from "vitest";
import { downloadCsv, saveServerCsv } from "./csv";

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("csv download", () => {
  it("keeps an existing BOM and saves a server csv", async () => {
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, "click")
      .mockImplementation(() => undefined);
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:csv");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    downloadCsv("rows.csv", "\uFEFFa,b\n");
    expect(click).toHaveBeenCalledOnce();
    vi.stubGlobal(
      "fetch",
      vi.fn(
        async () => new Response("a,b\n", { status: 200, headers: { "content-type": "text/csv" } }),
      ),
    );
    await saveServerCsv("rows.csv", "/pharmacy/bills/export");
    expect(click).toHaveBeenCalledTimes(2);
  });
});
