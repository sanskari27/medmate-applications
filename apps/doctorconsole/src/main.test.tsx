import { describe, expect, it, vi } from "vitest";

describe("main", () => {
  it("mounts the console into #root", async () => {
    vi.resetModules();
    document.body.innerHTML = '<div id="root"></div>';
    await import("./main");
    await vi.waitFor(() => {
      expect(document.getElementById("root")?.textContent).toContain("The clinic, on one screen.");
    });
  });

  it("refuses to start without #root", async () => {
    vi.resetModules();
    document.body.innerHTML = "";
    await expect(import("./main")).rejects.toThrow("Missing #root");
  });
});
