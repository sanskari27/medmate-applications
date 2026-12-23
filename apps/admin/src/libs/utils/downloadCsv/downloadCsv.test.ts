import { afterEach, describe, expect, it, vi } from "vitest";
import { downloadCsv } from "./downloadCsv";

afterEach(() => {
  vi.restoreAllMocks();
  Reflect.deleteProperty(URL, "createObjectURL");
  Reflect.deleteProperty(URL, "revokeObjectURL");
});

describe("downloadCsv", () => {
  it("saves the text under the given name and frees the address", () => {
    URL.createObjectURL = vi.fn(() => "blob:csv");
    URL.revokeObjectURL = vi.fn();
    let saved = "";
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      saved = `${this.download} ${this.href}`;
    });
    downloadCsv("list.csv", "a,b");
    expect(saved).toBe("list.csv blob:csv");
    expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:csv");
  });
});
