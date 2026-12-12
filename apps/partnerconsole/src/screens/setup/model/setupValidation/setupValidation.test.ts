import { describe, expect, it } from "vitest";
import { hasDocument, emptyDraft } from "../draft";
import { stepIssue } from "./setupValidation";
import type { SetupDraft } from "@/libs/utils/setupUtils/types";

function validDraft(): SetupDraft {
  return {
    ...emptyDraft(),
    pharmacyType: "pharmacy",
    name: "Care Pharmacy",
    registrationType: "Proprietorship",
    industry: "Pharmacy & Healthcare",
    email: "owner@example.com",
    address: "12 Market Road",
    city: "Bengaluru",
    pincode: "560001",
    state: "Karnataka",
    latitude: 12.9716,
    longitude: 77.5946,
    gstin: "29ABCDE1234F1Z5",
    pan: "ABCDE1234F",
    drugLicenceNo: "DL-1",
    fssaiNo: "FSSAI-1",
    tradeLicenceNo: "TL-1",
    pharmacistName: "Asha Rao",
    invoicePrefix: "CARE",
    stored: [
      { slot: "gst", contentType: "application/pdf", url: "/gst" },
      { slot: "pan", contentType: "image/png", url: "/pan" },
      { slot: "drug-licence", contentType: "image/png", url: "/drug" },
      { slot: "fssai", contentType: "image/png", url: "/fssai" },
      { slot: "trade-licence", contentType: "image/png", url: "/trade" },
      { slot: "pharmacist-certificate", contentType: "application/pdf", url: "/pharmacist" },
      { slot: "signature", contentType: "image/png", url: "/signature" },
    ],
  };
}

describe("stepIssue", () => {
  it("requires a pharmacy type", () => {
    const draft = validDraft();
    draft.pharmacyType = "";
    expect(stepIssue(draft, 1)).toBe("Pharmacy type is required");
    draft.pharmacyType = "hospital";
    expect(stepIssue(draft, 1)).toBeNull();
  });

  it("requires a map pin before the address", () => {
    const draft = validDraft();
    draft.latitude = null;
    draft.longitude = null;
    expect(stepIssue(draft, 2)).toBe("Pin your pharmacy on the map");
    draft.latitude = 12.9716;
    draft.longitude = 77.5946;
    expect(stepIssue(draft, 2)).toBeNull();
  });

  it("requires a six-digit pincode that does not start with zero", () => {
    const draft = validDraft();
    draft.pincode = "012345";
    expect(stepIssue(draft, 3)).toBe("Pincode is required");
    draft.pincode = "560001";
    expect(stepIssue(draft, 3)).toBeNull();
  });

  it("requires a GSTIN in the server pattern", () => {
    const draft = validDraft();
    draft.gstin = "bad";
    expect(stepIssue(draft, 4)).toBe("Enter a valid GSTIN");
  });

  it("accepts a stored document in place of a new file", () => {
    const draft = validDraft();
    draft.stored = draft.stored.filter((document) => document.slot !== "gst");
    expect(hasDocument(draft, "gst")).toBe(false);
    expect(stepIssue(draft, 4)).toBe("GST certificate is required");
    draft.stored = [...draft.stored, { slot: "gst", contentType: "application/pdf", url: "/gst" }];
    expect(stepIssue(draft, 4)).toBeNull();
  });

  it("requires the pharmacist certificate", () => {
    const draft = validDraft();
    draft.stored = draft.stored.filter((document) => document.slot !== "pharmacist-certificate");
    expect(stepIssue(draft, 5)).toBe("Pharmacist certificate is required");
    draft.stored = [
      ...draft.stored,
      { slot: "pharmacist-certificate", contentType: "application/pdf", url: "/pharmacist" },
    ];
    expect(stepIssue(draft, 5)).toBeNull();
  });
});

function fileOf(type: string, bytes: number) {
  const file = new File(["x"], "doc.bin", { type });
  Object.defineProperty(file, "size", { value: bytes });
  return file;
}

describe("stepIssue edges", () => {
  function check(step: number, message: string | null, mutate: (draft: SetupDraft) => void) {
    const draft = validDraft();
    mutate(draft);
    expect(stepIssue(draft, step)).toBe(message);
  }

  it("rejects out of range pins and ignores steps that have no rules", () => {
    expect(stepIssue(validDraft(), 0)).toBeNull();
    expect(stepIssue(validDraft(), 7)).toBeNull();
    expect(stepIssue(validDraft(), 8)).toBeNull();
    check(2, "Pin your pharmacy on the map", (draft) => {
      draft.latitude = 12;
      draft.longitude = null;
    });
    check(2, "Latitude is out of range", (draft) => {
      draft.latitude = Number.NaN;
    });
    check(2, "Latitude is out of range", (draft) => {
      draft.latitude = -91;
    });
    check(2, "Latitude is out of range", (draft) => {
      draft.latitude = 91;
    });
    check(2, "Longitude is out of range", (draft) => {
      draft.longitude = Number.NaN;
    });
    check(2, "Longitude is out of range", (draft) => {
      draft.longitude = -181;
    });
    check(2, "Longitude is out of range", (draft) => {
      draft.longitude = 181;
    });
  });

  it("rejects each business and address field", () => {
    check(1, "Pharmacy name is required", (draft) => {
      draft.name = " ";
    });
    check(1, "Pharmacy name is required", (draft) => {
      draft.name = "a".repeat(161);
    });
    check(1, "Tagline is too long", (draft) => {
      draft.tagline = "a".repeat(161);
    });
    check(1, "Business type is not recognised", (draft) => {
      draft.businessTypes = ["Nope"];
    });
    check(1, "Registration type is required", (draft) => {
      draft.registrationType = "Nope";
    });
    check(1, "Industry is required", (draft) => {
      draft.industry = "Nope";
    });
    check(1, "Email is required", (draft) => {
      draft.email = " ";
    });
    check(1, "Email is required", (draft) => {
      draft.email = `${"a".repeat(150)}@example.com`;
    });
    check(1, "Email is required", (draft) => {
      draft.email = "not-an-email";
    });
    check(3, "Billing address is required", (draft) => {
      draft.address = " ";
    });
    check(3, "Billing address is required", (draft) => {
      draft.address = "a".repeat(301);
    });
    check(3, "City is required", (draft) => {
      draft.city = " ";
    });
    check(3, "City is required", (draft) => {
      draft.city = "a".repeat(81);
    });
    check(3, "State is required", (draft) => {
      draft.state = "Nope";
    });
  });

  it("rejects each licence, a bad upload, and invoice extras", () => {
    check(4, "PAN number is required", (draft) => {
      draft.pan = "bad";
    });
    check(4, "PAN card is required", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "pan");
    });
    check(4, "Drug licence number is required", (draft) => {
      draft.drugLicenceNo = " ";
    });
    check(4, "Drug licence number is required", (draft) => {
      draft.drugLicenceNo = "a".repeat(41);
    });
    check(4, "Drug licence is required", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "drug-licence");
    });
    check(4, "FSSAI licence number is required", (draft) => {
      draft.fssaiNo = " ";
    });
    check(4, "FSSAI licence is required", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "fssai");
    });
    check(4, "Trade licence number is required", (draft) => {
      draft.tradeLicenceNo = " ";
    });
    check(4, "Trade licence is required", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "trade-licence");
    });
    check(4, "GST certificate must be an image or PDF", (draft) => {
      draft.files.gst = fileOf("text/plain", 10);
    });
    check(4, "GST certificate is too large", (draft) => {
      draft.files.gst = fileOf("application/pdf", 5 * 1024 * 1024 + 1);
    });
    check(4, null, (draft) => {
      draft.files.gst = fileOf("image/png; charset=binary", 10);
    });
    check(5, "Registered pharmacist name is required", (draft) => {
      draft.pharmacistName = " ";
    });
    check(5, "Registered pharmacist name is required", (draft) => {
      draft.pharmacistName = "a".repeat(161);
    });
    check(5, "Pharmacist certificate must be an image or PDF", (draft) => {
      draft.files["pharmacist-certificate"] = fileOf("text/plain", 10);
    });
    check(6, "Invoice prefix is required", (draft) => {
      draft.invoicePrefix = "bad prefix";
    });
    check(6, "Signature is required", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "signature");
    });
    check(6, "Signature must be an image", (draft) => {
      draft.files.signature = fileOf("application/pdf", 10);
    });
    check(6, "Signature must be an image", (draft) => {
      draft.files.signature = fileOf("image/gif", 10);
    });
    check(6, null, (draft) => {
      draft.files.signature = fileOf("image/jpg", 10);
    });
    check(6, "Signature is too large", (draft) => {
      draft.files.signature = fileOf("image/jpeg", 2 * 1024 * 1024 + 1);
    });
    check(6, "Terms are too long", (draft) => {
      draft.terms = "a".repeat(4001);
    });
    check(6, "Logo must be an image", (draft) => {
      draft.files.logo = fileOf("application/pdf", 10);
    });
    check(6, null, (draft) => {
      draft.files.logo = fileOf("image/jpg", 10);
      draft.files.signature = fileOf("image/webp", 10);
    });
  });
});
