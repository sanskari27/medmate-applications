import { describe, expect, it, vi } from "vitest";
import type { PatientRow } from "@/libs/utils/patientsUtils/model";
import {
  collectHref,
  download,
  exportCsv,
  exportText,
  messageHref,
  rupee,
  segmentLabel,
  visitDate,
} from "./patientsView";

const ada: PatientRow = {
  phone: "9886012345",
  name: "Ada",
  orders: 2,
  spent: "250.00",
  units: 3,
  lastAt: "2026-11-13T09:00:00Z",
  rx: false,
  points: 2,
  tier: "New",
  segments: ["regular"],
  creditOutstanding: "24.00",
  daysSince: 0,
};

describe("patient export", () => {
  it("builds a csv row and a collect link", () => {
    expect(exportCsv([ada])).toContain("Ada,9886012345,2,3,250.00,2");
    const link = collectHref(ada.phone, ada.name, ada.creditOutstanding);
    expect(link.startsWith("https://wa.me/919886012345?text=")).toBe(true);
    expect(decodeURIComponent(link)).toContain("Ada");
    expect(decodeURIComponent(link)).toContain("₹24.00");
  });
});

describe("rupee", () => {
  it("formats amounts with Indian grouping", () => {
    expect(rupee("8581708.45")).toBe("₹85,81,708.45");
    expect(rupee(null)).toBe("—");
    expect(rupee(undefined)).toBe("—");
    expect(rupee("")).toBe("—");
    expect(rupee("nope")).toBe("₹nope");
  });
});

describe("patient links", () => {
  it("labels every segment and builds sms and whatsapp links", () => {
    expect(segmentLabel("high-value")).toBe("High value");
    expect(segmentLabel("lapsed")).toBe("Lapsed / at-risk");
    expect(segmentLabel("new")).toBe("New");
    expect(segmentLabel("credit")).toBe("On credit");
    expect(segmentLabel("regular")).toBe("Regular");
    expect(segmentLabel("chronic")).toBe("Chronic care");
    expect(segmentLabel("vip")).toBe("vip");
    expect(visitDate("2026-11-13T09:00:00Z")).toContain("2026");
    expect(messageHref("sms", ada.phone, "Hello")).toBe(`sms:${ada.phone}?body=Hello`);
    expect(messageHref("whatsapp", ada.phone, "Hello")).toContain("https://wa.me/91");
    expect(exportText([ada])).toContain("Ada 9886012345");
  });

  it("clicks a download link", () => {
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, "click")
      .mockImplementation(() => undefined);
    vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:patients");
    vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => undefined);
    download("patients.csv", "a", "text/csv");
    expect(click).toHaveBeenCalledOnce();
  });
});
