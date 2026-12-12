import { describe, expect, it } from "vitest";
import { DOCUMENT_SLOTS } from "./types";

describe("setup document slots", () => {
  it("lists the upload slots", () => {
    expect(DOCUMENT_SLOTS).toContain("gst");
    expect(DOCUMENT_SLOTS).toContain("signature");
  });
});
