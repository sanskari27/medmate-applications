import { describe, expect, it } from "vitest";
import { closedWeek } from "@/components/organisms/OpeningHours";
import type { PharmacyApplication } from "@/libs/utils/setupUtils/types";
import {
  applicationForm,
  applyPatch,
  draftFromApplication,
  emptyDraft,
  hasDocument,
  storedDocument,
} from "./draft";

describe("draft", () => {
  it("patches a name and finds a stored document", () => {
    const draft = {
      ...applyPatch(emptyDraft(), { name: "Care" }),
      stored: [{ slot: "gst", contentType: "image/png", url: "https://files.example/gst" }],
    };
    expect(draft.name).toBe("Care");
    expect(storedDocument(draft, "gst")?.url).toContain("gst");
    expect(hasDocument(draft, "gst")).toBe(true);
    expect(hasDocument(emptyDraft(), "pan")).toBe(false);
  });

  it("drops a cleared file and keeps slots that were not patched", () => {
    const logo = new File(["a"], "logo.png", { type: "image/png" });
    const gst = new File(["b"], "gst.pdf", { type: "application/pdf" });
    const withLogo = applyPatch(emptyDraft(), { files: { logo } });
    const next = applyPatch(withLogo, { files: { gst, logo: undefined }, name: "Care" });
    expect(next.files.logo).toBeUndefined();
    expect(next.files.gst).toBe(gst);
    expect(next.stored).toEqual([]);
    expect(applyPatch(withLogo, { name: "Only" }).files.logo).toBe(logo);
  });

  it("fills null application fields and writes optional form parts", () => {
    const blank = draftFromApplication({
      pharmacyId: "id",
      status: "incomplete",
      rejection: null,
      phone: "+911234567890",
      name: null,
      tagline: null,
      email: null,
      address: null,
      city: null,
      state: null,
      pincode: null,
      latitude: null,
      longitude: null,
      businessTypes: undefined,
      industry: null,
      registrationType: null,
      pharmacyType: null,
      gstin: null,
      pan: null,
      drugLicenceNo: null,
      fssaiNo: null,
      tradeLicenceNo: null,
      enableTds: false,
      enableTcs: false,
      pharmacistName: null,
      invoicePrefix: null,
      terms: null,
      acceptOnlineOrders: false,
      selfOrderKiosk: false,
      eInvoicing: false,
      looseSelling: false,
      lowStockAlerts: true,
      submittedAt: null,
      documents: undefined,
    } as unknown as PharmacyApplication);
    expect(blank.name).toBe("");
    expect(blank.businessTypes).toEqual([]);
    expect(blank.latitude).toBeNull();
    expect(blank.stored).toEqual([]);
    const sparse = applicationForm(blank);
    expect(sparse.get("tagline")).toBeNull();
    expect(sparse.get("latitude")).toBeNull();
    expect(sparse.get("terms")).toBeNull();
    expect(sparse.get("openingHours")).toBeNull();
    expect(sparse.get("logo")).toBeNull();

    const logo = new File(["a"], "logo.png", { type: "image/png" });
    const full = applicationForm({
      ...blank,
      name: " Care ",
      tagline: " Hi ",
      latitude: 12.5,
      longitude: 77.5,
      terms: " Pay ",
      businessTypes: ["Retail Pharmacy"],
      openingHours: closedWeek(),
      files: { logo },
    });
    expect(full.get("name")).toBe("Care");
    expect(full.get("tagline")).toBe("Hi");
    expect(full.get("latitude")).toBe("12.5");
    expect(full.get("longitude")).toBe("77.5");
    expect(full.get("terms")).toBe("Pay");
    expect(full.getAll("businessTypes")).toEqual(["Retail Pharmacy"]);
    expect(full.get("openingHours")).toBeTruthy();
    expect(full.get("logo")).toBe(logo);
  });
});
