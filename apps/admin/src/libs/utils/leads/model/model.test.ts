import { describe, expect, it } from "vitest";
import { contactLine, fieldValue, formLabel, formatWhen, siteLabel, statusLabel } from "./model";

describe("lead labels", () => {
  it("names the site and a new lead", () => {
    expect(siteLabel("nammamedmate")).toBe("Namma MedMate");
    expect(statusLabel("new")).toBe("New");
  });

  it("names the other sites, forms, and contact lines", () => {
    expect(siteLabel("medmatepharmacy")).toBe("MedMate Pharmacy");
    expect(siteLabel("other")).toBe("other");
    expect(formLabel("contact")).toBe("Contact");
    expect(formLabel("demo")).toBe("Demo");
    expect(formLabel("early-access")).toBe("Early access");
    expect(formLabel("pharmacy-partner")).toBe("Pharmacy partner");
    expect(formLabel("other")).toBe("other");
    expect(statusLabel("contacted")).toBe("Contacted");
    expect(statusLabel("other")).toBe("other");
    expect(contactLine({ type: "demo", phone: "999", email: "a@b.c" })).toBe("Demo · 999");
    expect(contactLine({ type: "contact", phone: null, email: "a@b.c" })).toBe("Contact · a@b.c");
    expect(contactLine({ type: "contact", phone: "", email: "" })).toBe("Contact · —");
    expect(formatWhen("not-a-date")).toBe("not-a-date");
    expect(formatWhen("2026-01-02T03:04:00Z")).not.toBe("2026-01-02T03:04:00Z");
    expect(fieldValue(null)).toBe("—");
    expect(fieldValue("")).toBe("—");
    expect(fieldValue(true)).toBe("Yes");
    expect(fieldValue(false)).toBe("No");
    expect(fieldValue("Ada")).toBe("Ada");
  });
});
