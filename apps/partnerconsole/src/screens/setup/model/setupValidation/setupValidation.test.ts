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
    expect(stepIssue(draft, 1)).toBe("Choose whether this is a pharmacy or a hospital pharmacy.");
    draft.pharmacyType = "hospital";
    expect(stepIssue(draft, 1)).toBeNull();
  });

  it("requires a map pin before the address", () => {
    const draft = validDraft();
    draft.latitude = null;
    draft.longitude = null;
    expect(stepIssue(draft, 2)).toBe("Pin your pharmacy on the map so we can save its location.");
    draft.latitude = 12.9716;
    draft.longitude = 77.5946;
    expect(stepIssue(draft, 2)).toBeNull();
  });

  it("requires a six-digit pincode that does not start with zero", () => {
    const draft = validDraft();
    draft.pincode = "012345";
    expect(stepIssue(draft, 3)).toBe("Enter a 6-digit pincode that does not start with 0.");
    draft.pincode = "560001";
    expect(stepIssue(draft, 3)).toBeNull();
  });

  it("requires a GSTIN in the server pattern", () => {
    const draft = validDraft();
    draft.gstin = "bad";
    expect(stepIssue(draft, 4)).toBe("Enter a 15-character GSTIN, such as 29ABCDE1234F1Z5.");
  });

  it("accepts a stored document in place of a new file", () => {
    const draft = validDraft();
    draft.stored = draft.stored.filter((document) => document.slot !== "gst");
    expect(hasDocument(draft, "gst")).toBe(false);
    expect(stepIssue(draft, 4)).toBe("Add the GST certificate to continue.");
    draft.stored = [...draft.stored, { slot: "gst", contentType: "application/pdf", url: "/gst" }];
    expect(stepIssue(draft, 4)).toBeNull();
  });

  it("requires the pharmacist certificate", () => {
    const draft = validDraft();
    draft.stored = draft.stored.filter((document) => document.slot !== "pharmacist-certificate");
    expect(stepIssue(draft, 5)).toBe("Add the Pharmacist certificate to continue.");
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
    check(2, "Pin your pharmacy on the map so we can save its location.", (draft) => {
      draft.latitude = 12;
      draft.longitude = null;
    });
    check(2, "Latitude must be between -90 and 90. Move the pin and try again.", (draft) => {
      draft.latitude = Number.NaN;
    });
    check(2, "Latitude must be between -90 and 90. Move the pin and try again.", (draft) => {
      draft.latitude = -91;
    });
    check(2, "Latitude must be between -90 and 90. Move the pin and try again.", (draft) => {
      draft.latitude = 91;
    });
    check(2, "Longitude must be between -180 and 180. Move the pin and try again.", (draft) => {
      draft.longitude = Number.NaN;
    });
    check(2, "Longitude must be between -180 and 180. Move the pin and try again.", (draft) => {
      draft.longitude = -181;
    });
    check(2, "Longitude must be between -180 and 180. Move the pin and try again.", (draft) => {
      draft.longitude = 181;
    });
  });

  it("rejects each business and address field", () => {
    check(1, "Enter a pharmacy name of 160 characters or fewer.", (draft) => {
      draft.name = " ";
    });
    check(1, "Enter a pharmacy name of 160 characters or fewer.", (draft) => {
      draft.name = "a".repeat(161);
    });
    check(1, "Shorten the tagline to 160 characters or fewer.", (draft) => {
      draft.tagline = "a".repeat(161);
    });
    check(1, "Choose a business type from the list.", (draft) => {
      draft.businessTypes = ["Nope"];
    });
    check(1, "Choose a registration type from the list.", (draft) => {
      draft.registrationType = "Nope";
    });
    check(1, "Choose an industry from the list.", (draft) => {
      draft.industry = "Nope";
    });
    check(1, "Enter a valid email address of 160 characters or fewer.", (draft) => {
      draft.email = " ";
    });
    check(1, "Enter a valid email address of 160 characters or fewer.", (draft) => {
      draft.email = `${"a".repeat(150)}@example.com`;
    });
    check(1, "Enter a valid email address of 160 characters or fewer.", (draft) => {
      draft.email = "not-an-email";
    });
    check(3, "Enter the billing address, up to 300 characters.", (draft) => {
      draft.address = " ";
    });
    check(3, "Enter the billing address, up to 300 characters.", (draft) => {
      draft.address = "a".repeat(301);
    });
    check(3, "Enter the city, up to 80 characters.", (draft) => {
      draft.city = " ";
    });
    check(3, "Enter the city, up to 80 characters.", (draft) => {
      draft.city = "a".repeat(81);
    });
    check(3, "Choose a state from the list.", (draft) => {
      draft.state = "Nope";
    });
  });

  it("rejects each licence, a bad upload, and invoice extras", () => {
    check(4, "Enter a 10-character PAN, such as ABCDE1234F.", (draft) => {
      draft.pan = "bad";
    });
    check(4, "Add the PAN card to continue.", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "pan");
    });
    check(4, "Enter the drug licence number, up to 40 characters.", (draft) => {
      draft.drugLicenceNo = " ";
    });
    check(4, "Enter the drug licence number, up to 40 characters.", (draft) => {
      draft.drugLicenceNo = "a".repeat(41);
    });
    check(4, "Add the Drug licence to continue.", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "drug-licence");
    });
    check(4, "Enter the fssai licence number, up to 40 characters.", (draft) => {
      draft.fssaiNo = " ";
    });
    check(4, "Add the FSSAI licence to continue.", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "fssai");
    });
    check(4, "Enter the trade licence number, up to 40 characters.", (draft) => {
      draft.tradeLicenceNo = " ";
    });
    check(4, "Add the Trade licence to continue.", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "trade-licence");
    });
    check(4, "GST certificate must be a JPEG, PNG, WebP, or PDF.", (draft) => {
      draft.files.gst = fileOf("text/plain", 10);
    });
    check(4, "GST certificate must be 5 MB or smaller.", (draft) => {
      draft.files.gst = fileOf("application/pdf", 5 * 1024 * 1024 + 1);
    });
    check(4, null, (draft) => {
      draft.files.gst = fileOf("image/png; charset=binary", 10);
    });
    check(5, "Enter the registered pharmacist's name, up to 160 characters.", (draft) => {
      draft.pharmacistName = " ";
    });
    check(5, "Enter the registered pharmacist's name, up to 160 characters.", (draft) => {
      draft.pharmacistName = "a".repeat(161);
    });
    check(5, "Pharmacist certificate must be a JPEG, PNG, WebP, or PDF.", (draft) => {
      draft.files["pharmacist-certificate"] = fileOf("text/plain", 10);
    });
    check(6, "Enter an invoice prefix of 1–10 letters, numbers, or hyphens.", (draft) => {
      draft.invoicePrefix = "bad prefix";
    });
    check(6, "Enter an invoice prefix of 1–10 letters, numbers, or hyphens.", (draft) => {
      draft.invoicePrefix = "ELEVENCHARS";
    });
    check(6, "Add the Signature to continue.", (draft) => {
      draft.stored = draft.stored.filter((document) => document.slot !== "signature");
    });
    check(6, "Signature must be a JPEG, PNG, or WebP image.", (draft) => {
      draft.files.signature = fileOf("application/pdf", 10);
    });
    check(6, "Signature must be a JPEG, PNG, or WebP image.", (draft) => {
      draft.files.signature = fileOf("image/gif", 10);
    });
    check(6, null, (draft) => {
      draft.files.signature = fileOf("image/jpg", 10);
    });
    check(6, "Signature must be 2 MB or smaller.", (draft) => {
      draft.files.signature = fileOf("image/jpeg", 2 * 1024 * 1024 + 1);
    });
    check(6, "Shorten the terms to 4000 characters or fewer.", (draft) => {
      draft.terms = "a".repeat(4001);
    });
    check(6, "Logo must be a JPEG, PNG, or WebP image.", (draft) => {
      draft.files.logo = fileOf("application/pdf", 10);
    });
    check(6, null, (draft) => {
      draft.files.logo = fileOf("image/jpg", 10);
      draft.files.signature = fileOf("image/webp", 10);
    });
  });
});
