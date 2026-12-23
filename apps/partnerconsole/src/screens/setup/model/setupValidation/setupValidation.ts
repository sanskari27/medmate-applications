import { hasDocument } from "../draft";
import { BUSINESS_TYPES, INDUSTRIES, REGIONS, REGISTRATION_TYPES } from "../options";
import type { DocumentSlot, SetupDraft } from "@/libs/utils/setupUtils/types";

const GSTIN = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/;
const PAN = /^[A-Z]{5}[0-9]{4}[A-Z]$/;
const PINCODE = /^[1-9][0-9]{5}$/;
const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const PREFIX = /^[A-Za-z0-9-]{1,10}$/;
const DOCUMENT_TYPES = new Set(["image/jpeg", "image/png", "image/webp", "application/pdf"]);
const IMAGE_TYPES = new Set(["image/jpeg", "image/png", "image/webp"]);

function blank(value: string) {
  return value.trim().length === 0;
}

function media(type: string) {
  const base = type.split(";", 1)[0].trim().toLowerCase();
  return base === "image/jpg" ? "image/jpeg" : base;
}

function fileIssue(file: File | undefined, label: string, imageOnly: boolean) {
  if (!file) return null;
  const allowed = imageOnly ? IMAGE_TYPES : DOCUMENT_TYPES;
  if (!allowed.has(media(file.type))) {
    return imageOnly
      ? `${label} must be a JPEG, PNG, or WebP image.`
      : `${label} must be a JPEG, PNG, WebP, or PDF.`;
  }
  const max = imageOnly ? 2 * 1024 * 1024 : 5 * 1024 * 1024;
  if (file.size > max) {
    return imageOnly ? `${label} must be 2 MB or smaller.` : `${label} must be 5 MB or smaller.`;
  }
  return null;
}

function requiredFile(draft: SetupDraft, slot: DocumentSlot, label: string, imageOnly = false) {
  const chosen = fileIssue(draft.files[slot], label, imageOnly);
  if (chosen) return chosen;
  if (!hasDocument(draft, slot)) return `Add the ${label} to continue.`;
  return null;
}

function known(value: string, options: readonly string[]) {
  return options.includes(value);
}

export function stepIssue(draft: SetupDraft, step: number) {
  if (step === 1) return businessIssue(draft);
  if (step === 2) return pinIssue(draft);
  if (step === 3) return locationIssue(draft);
  if (step === 4) return taxIssue(draft);
  if (step === 5) return pharmacistIssue(draft);
  if (step === 6) return invoiceIssue(draft);
  return null;
}

function pinIssue(draft: SetupDraft) {
  if (draft.latitude == null || draft.longitude == null) {
    return "Pin your pharmacy on the map so we can save its location.";
  }
  if (!Number.isFinite(draft.latitude) || draft.latitude < -90 || draft.latitude > 90) {
    return "Latitude must be between -90 and 90. Move the pin and try again.";
  }
  if (!Number.isFinite(draft.longitude) || draft.longitude < -180 || draft.longitude > 180) {
    return "Longitude must be between -180 and 180. Move the pin and try again.";
  }
  return null;
}

function businessIssue(draft: SetupDraft) {
  if (draft.pharmacyType !== "pharmacy" && draft.pharmacyType !== "hospital") {
    return "Choose whether this is a pharmacy or a hospital pharmacy.";
  }
  if (blank(draft.name) || draft.name.trim().length > 160) {
    return "Enter a pharmacy name of 160 characters or fewer.";
  }
  if (draft.tagline.trim().length > 160) return "Shorten the tagline to 160 characters or fewer.";
  for (const type of draft.businessTypes) {
    if (!known(type, BUSINESS_TYPES)) return "Choose a business type from the list.";
  }
  if (!known(draft.registrationType, REGISTRATION_TYPES)) {
    return "Choose a registration type from the list.";
  }
  if (!known(draft.industry, INDUSTRIES)) return "Choose an industry from the list.";
  if (blank(draft.email) || draft.email.trim().length > 160 || !EMAIL.test(draft.email.trim())) {
    return "Enter a valid email address of 160 characters or fewer.";
  }
  return null;
}

function locationIssue(draft: SetupDraft) {
  if (blank(draft.address) || draft.address.trim().length > 300)
    return "Enter the billing address, up to 300 characters.";
  if (blank(draft.city) || draft.city.trim().length > 80) {
    return "Enter the city, up to 80 characters.";
  }
  if (!PINCODE.test(draft.pincode.trim())) {
    return "Enter a 6-digit pincode that does not start with 0.";
  }
  if (!known(draft.state, REGIONS)) return "Choose a state from the list.";
  return null;
}

function licenceNumber(value: string, label: string) {
  if (blank(value) || value.trim().length > 40) {
    return `Enter the ${label.toLowerCase()} number, up to 40 characters.`;
  }
  return null;
}

function taxIssue(draft: SetupDraft) {
  if (!GSTIN.test(draft.gstin.trim().toUpperCase())) {
    return "Enter a 15-character GSTIN, such as 29ABCDE1234F1Z5.";
  }
  const gst = requiredFile(draft, "gst", "GST certificate");
  if (gst) return gst;
  if (!PAN.test(draft.pan.trim().toUpperCase())) {
    return "Enter a 10-character PAN, such as ABCDE1234F.";
  }
  const pan = requiredFile(draft, "pan", "PAN card");
  if (pan) return pan;
  const drug = licenceNumber(draft.drugLicenceNo, "Drug licence");
  if (drug) return drug;
  const drugFile = requiredFile(draft, "drug-licence", "Drug licence");
  if (drugFile) return drugFile;
  const fssai = licenceNumber(draft.fssaiNo, "FSSAI licence");
  if (fssai) return fssai;
  const fssaiFile = requiredFile(draft, "fssai", "FSSAI licence");
  if (fssaiFile) return fssaiFile;
  const trade = licenceNumber(draft.tradeLicenceNo, "Trade licence");
  if (trade) return trade;
  return requiredFile(draft, "trade-licence", "Trade licence");
}

function pharmacistIssue(draft: SetupDraft) {
  if (blank(draft.pharmacistName) || draft.pharmacistName.trim().length > 160) {
    return "Enter the registered pharmacist's name, up to 160 characters.";
  }
  return requiredFile(draft, "pharmacist-certificate", "Pharmacist certificate");
}

function invoiceIssue(draft: SetupDraft) {
  if (!PREFIX.test(draft.invoicePrefix.trim())) {
    return "Enter an invoice prefix of 1–10 letters, numbers, or hyphens.";
  }
  const signature = requiredFile(draft, "signature", "Signature", true);
  if (signature) return signature;
  if (draft.terms.trim().length > 4000) return "Shorten the terms to 4000 characters or fewer.";
  return fileIssue(draft.files.logo, "Logo", true);
}
