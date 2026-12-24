import type { Account } from "@/libs/types";
import type { ApplicationDetail, WaitingStatus } from "@/libs/types/reviews";
import type { FieldSection } from "@/libs/types/fieldSection";
import type { Tone } from "@/libs/types/tone";
import { can } from "@/libs/utils/portalAccount/portalAccount";
import { codeLabel } from "@/libs/utils/codeLabel";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { licenceNumber } from "@/libs/utils/pharmacy/ownerModel";

export type DecisionRoute = "compliance-decision" | "admin-decision";

export function stageLabel(status: WaitingStatus): string {
  return status === "pending_compliance" ? "Compliance review" : "Final review";
}

export function statusLabel(status: string): string {
  if (status === "pending_compliance" || status === "pending_admin") {
    return stageLabel(status);
  }
  if (status === "incomplete") return "Incomplete";
  if (status === "rejected") return "Rejected";
  if (status === "approved") return "Approved";
  return status;
}

export function statusTone(status: string): Tone {
  if (status === "pending_compliance" || status === "pending_admin") return "warn";
  if (status === "rejected") return "bad";
  if (status === "approved") return "good";
  return "quiet";
}

function pinValue(latitude: number | null | undefined, longitude: number | null | undefined) {
  if (latitude == null || longitude == null) return "—";
  return `${latitude}, ${longitude}`;
}

export function textValue(value: string | null | undefined): string {
  const trimmed = value?.trim() ?? "";
  return trimmed.length > 0 ? trimmed : "—";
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

export function decisionRoute(account: Account, status: string): DecisionRoute | null {
  if (status === "pending_compliance" && can(account, "applications:act")) {
    return "compliance-decision";
  }
  if (status === "pending_admin" && can(account, "applications-final:act")) {
    return "admin-decision";
  }
  return null;
}

export function decisionNote(account: Account, status: string): string | null {
  if (decisionRoute(account, status)) return null;
  if (status === "pending_admin") return "Final review is with admin.";
  return "This application is not waiting for review.";
}

export function applicationSections(detail: ApplicationDetail): FieldSection[] {
  const extraDetails = detail.extraDetails ?? [];
  return [
    {
      title: "Summary",
      rows: [
        { label: "Pharmacy id", value: textValue(detail.pharmacyId) },
        { label: "Status", value: statusLabel(detail.status) },
        { label: "Phone", value: textValue(detail.phone) },
        { label: "Email", value: textValue(detail.email) },
        ...(detail.rejection
          ? [
              {
                label: "Rejection",
                value: `${detail.rejection.stage === "compliance" ? "Compliance" : detail.rejection.stage === "admin" ? "Final review" : detail.rejection.stage} · ${textValue(detail.rejection.comment)}`,
              },
            ]
          : []),
        {
          label: "Submitted",
          value: detail.submittedAt ? formatWhen(detail.submittedAt) : "—",
          dateTime: detail.submittedAt ?? undefined,
        },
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
    {
      title: "Licences",
      rows: [
        licenceNumber("GSTIN", "gstin", detail.gstin),
        licenceNumber("PAN", "pan", detail.pan),
        licenceNumber("Drug licence number", "drugLicenceNo", detail.drugLicenceNo),
        licenceNumber("FSSAI number", "fssaiNo", detail.fssaiNo),
        licenceNumber("Trade licence number", "tradeLicenceNo", detail.tradeLicenceNo),
        { label: "TDS", value: yesNo(detail.enableTds) },
        { label: "TCS", value: yesNo(detail.enableTcs) },
      ],
    },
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
