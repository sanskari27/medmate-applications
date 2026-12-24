import type { BlockState, OwnerDetail, OwnerDocument } from "@/libs/types/pharmacy";
import type { FieldSection } from "@/libs/types/fieldSection";
import type { Tone } from "@/libs/types/tone";
import { codeLabel } from "@/libs/utils/codeLabel";
import { displayDateTime } from "@/libs/utils/dateUtils";

const SLOT_LABELS: Record<string, string> = {
  logo: "Logo",
  gst: "GST certificate",
  pan: "PAN card",
  "drug-licence": "Drug licence",
  fssai: "FSSAI",
  "trade-licence": "Trade licence",
  "pharmacist-certificate": "Pharmacist certificate",
  signature: "Signature",
};

const DOCUMENT_SLOTS = Object.keys(SLOT_LABELS);

export function statusLabel(status: string): string {
  if (status === "incomplete") return "Incomplete";
  if (status === "rejected") return "Rejected";
  if (status === "pending_compliance") return "Compliance review";
  if (status === "pending_admin") return "Final review";
  if (status === "approved") return "Approved";
  return status;
}

export function statusTone(status: string): Tone {
  if (status === "pending_compliance" || status === "pending_admin") return "warn";
  if (status === "rejected") return "bad";
  if (status === "approved") return "good";
  return "quiet";
}

export function blockTone(state: BlockState): Tone {
  if (state === "requested") return "warn";
  return state === "blocked" ? "bad" : "quiet";
}

export function blockLabel(state: BlockState): string {
  if (state === "requested") return "Block requested";
  if (state === "blocked") return "Blocked";
  return "Active";
}

export function slotLabel(slot: string): string {
  return SLOT_LABELS[slot] ?? slot;
}

export function missingSlots(documents: OwnerDocument[]): string[] {
  const present = new Set(documents.map((document) => document.slot));
  return DOCUMENT_SLOTS.filter((slot) => !present.has(slot));
}

export function stageName(stage: string): string {
  if (stage === "compliance") return "Compliance";
  if (stage === "admin") return "Final review";
  return stage;
}

export function decisionName(decision: string): string {
  if (decision === "approve") return "Approved";
  if (decision === "reject") return "Rejected";
  return decision;
}

export function textValue(value: string | null | undefined): string {
  const trimmed = value?.trim() ?? "";
  return trimmed.length > 0 ? trimmed : "—";
}

function pinValue(latitude: number | null | undefined, longitude: number | null | undefined) {
  if (latitude == null || longitude == null) return "—";
  return `${latitude}, ${longitude}`;
}

export function yesNo(value: boolean): string {
  return value ? "Yes" : "No";
}

export function listValue(values: string[] | null | undefined): string {
  return values && values.length > 0 ? values.join(", ") : "—";
}

export function formatWhen(value: string): string {
  const formatted = displayDateTime(value);
  return formatted === "—" ? value : formatted;
}

export function rowName(name: string | null, phone: string): string {
  const trimmed = name?.trim() ?? "";
  return trimmed.length > 0 ? trimmed : phone;
}

/** The server sends only the end. The whole number needs a reason, see `pharmaciesService.number`. */
export function licenceNumber(label: string, field: string, value: string | null | undefined) {
  return { label, value: value ?? "", masked: { field, right: "pharmacy-tax:read" as const } };
}

/** The licences are left out for a role that cannot read them, so an empty value is never a guess. */
export function ownerSections(detail: OwnerDetail, papers: boolean): FieldSection[] {
  const extraDetails = detail.extraDetails ?? [];
  return [
    {
      title: "Summary",
      rows: [
        { label: "Pharmacy id", value: textValue(detail.pharmacyId) },
        { label: "Status", value: statusLabel(detail.status) },
        { label: "Account", value: blockLabel(detail.blockState) },
        { label: "Phone", value: textValue(detail.phone) },
        { label: "Email", value: textValue(detail.email) },
        {
          label: "Created",
          value: detail.createdAt ? formatWhen(detail.createdAt) : "—",
          dateTime: detail.createdAt ?? undefined,
        },
        {
          label: "Submitted",
          value: detail.submittedAt ? formatWhen(detail.submittedAt) : "—",
          dateTime: detail.submittedAt ?? undefined,
        },
        ...(detail.rejection
          ? [
              {
                label: "Rejection",
                value: `${stageName(detail.rejection.stage)} · ${textValue(detail.rejection.comment)}`,
              },
            ]
          : []),
      ],
    },
    {
      title: "Pharmacy",
      rows: [
        { label: "Name", value: textValue(detail.name) },
        { label: "Tagline", value: textValue(detail.tagline) },
        { label: "Address", value: textValue(detail.address) },
        { label: "City", value: textValue(detail.city) },
        { label: "State", value: textValue(detail.state) },
        { label: "Pincode", value: textValue(detail.pincode) },
        { label: "Map pin", value: pinValue(detail.latitude, detail.longitude) },
      ],
    },
    {
      title: "Registration",
      rows: [
        { label: "Business types", value: listValue(detail.businessTypes?.map(codeLabel)) },
        { label: "Industry", value: codeLabel(textValue(detail.industry)) },
        { label: "Registration type", value: codeLabel(textValue(detail.registrationType)) },
        { label: "Pharmacy type", value: codeLabel(textValue(detail.pharmacyType)) },
      ],
    },
    ...(papers
      ? [
          {
            title: "Licences",
            rows: [
              licenceNumber("GSTIN", "gstin", detail.gstin),
              licenceNumber("PAN", "pan", detail.pan),
              licenceNumber("Drug licence number", "drugLicenceNo", detail.drugLicenceNo),
              licenceNumber("FSSAI number", "fssaiNo", detail.fssaiNo),
              licenceNumber("Trade licence number", "tradeLicenceNo", detail.tradeLicenceNo),
              { label: "TDS", value: yesNo(Boolean(detail.enableTds)) },
              { label: "TCS", value: yesNo(Boolean(detail.enableTcs)) },
            ],
          },
        ]
      : []),
    {
      title: "Billing",
      rows: [
        { label: "Pharmacist name", value: textValue(detail.pharmacistName) },
        { label: "Invoice prefix", value: textValue(detail.invoicePrefix) },
        { label: "Terms", value: textValue(detail.terms) },
        { label: "Online orders", value: yesNo(detail.acceptOnlineOrders) },
        { label: "Self-order kiosk", value: yesNo(detail.selfOrderKiosk) },
        { label: "e-Invoicing", value: yesNo(detail.eInvoicing) },
        { label: "Loose selling", value: yesNo(detail.looseSelling) },
        { label: "Low-stock alerts", value: yesNo(detail.lowStockAlerts) },
      ],
    },
    ...(extraDetails.length === 0
      ? []
      : [
          {
            title: "Extra details",
            rows: extraDetails.map((item) => ({
              label: textValue(item.label),
              value: textValue(item.value),
            })),
          },
        ]),
  ];
}
