import type { DocumentSlot } from "@/libs/utils/profileUtils/model";

export const PHARMACY_TYPE_OPTIONS = [
  { value: "", label: "Not set" },
  { value: "pharmacy", label: "Pharmacy" },
  { value: "hospital", label: "Hospital" },
] as const;

export const REGISTRATION_TYPES = [
  "Proprietorship",
  "Partnership",
  "Private Limited Company",
  "LLP",
  "HUF",
  "Public Limited Company",
  "Not Registered",
] as const;

export const INDUSTRIES = [
  "Pharmacy & Healthcare",
  "Retail",
  "Wholesale",
  "Hospital / Clinic",
  "Diagnostics",
] as const;

export const BUSINESS_TYPES = [
  "Retail Pharmacy",
  "Wholesale / Distribution",
  "Hospital Pharmacy",
  "Online Pharmacy",
  "Ayurvedic / Generic",
  "Surgicals & Equipment",
] as const;

export const REGIONS = [
  "Andhra Pradesh",
  "Arunachal Pradesh",
  "Assam",
  "Bihar",
  "Chhattisgarh",
  "Goa",
  "Gujarat",
  "Haryana",
  "Himachal Pradesh",
  "Jharkhand",
  "Karnataka",
  "Kerala",
  "Madhya Pradesh",
  "Maharashtra",
  "Manipur",
  "Meghalaya",
  "Mizoram",
  "Nagaland",
  "Odisha",
  "Punjab",
  "Rajasthan",
  "Sikkim",
  "Tamil Nadu",
  "Telangana",
  "Tripura",
  "Uttar Pradesh",
  "Uttarakhand",
  "West Bengal",
  "Andaman and Nicobar Islands",
  "Chandigarh",
  "Dadra and Nagar Haveli and Daman and Diu",
  "Delhi",
  "Jammu and Kashmir",
  "Ladakh",
  "Lakshadweep",
  "Puducherry",
] as const;

export const DOCUMENT_ACCEPT = "image/jpeg,image/png,image/webp,application/pdf";
export const IMAGE_ACCEPT = "image/jpeg,image/png,image/webp";

export function choiceOptions(values: readonly string[]) {
  return [{ value: "", label: "Select" }, ...values.map((value) => ({ value, label: value }))];
}

export const LICENCES: {
  slot: DocumentSlot;
  number: "gstin" | "pan" | "drugLicenceNo" | "fssaiNo" | "tradeLicenceNo";
  numberLabel: string;
  fileLabel: string;
  maxLength: number;
}[] = [
  {
    slot: "gst",
    number: "gstin",
    numberLabel: "GSTIN *",
    fileLabel: "GST certificate",
    maxLength: 15,
  },
  { slot: "pan", number: "pan", numberLabel: "PAN *", fileLabel: "PAN card", maxLength: 10 },
  {
    slot: "drug-licence",
    number: "drugLicenceNo",
    numberLabel: "Drug licence (D.L.)",
    fileLabel: "Drug licence file",
    maxLength: 40,
  },
  {
    slot: "fssai",
    number: "fssaiNo",
    numberLabel: "FSSAI licence",
    fileLabel: "FSSAI licence file",
    maxLength: 40,
  },
  {
    slot: "trade-licence",
    number: "tradeLicenceNo",
    numberLabel: "Trade licence",
    fileLabel: "Trade licence file",
    maxLength: 40,
  },
];

export const SECTIONS = [
  { id: "section-business", label: "Business" },
  { id: "section-location", label: "Location" },
  { id: "section-hours", label: "Opening hours" },
  { id: "section-licences", label: "Licences & tax" },
  { id: "section-invoice", label: "Invoice details" },
  { id: "section-more", label: "More details" },
] as const;

export type SectionId = (typeof SECTIONS)[number]["id"];
