import {
  gstinProblem,
  panProblem,
  type DocumentSlot,
  type ProfileDocument,
  type ProfileForm,
} from "@/libs/utils/profileUtils/model";
import { DOCUMENT_ACCEPT } from "@/screens/profile/model/options";
import { Field, Input, Stack, Text } from "@medmate/ui";
import { CardTitle, ToggleRow } from "../controls";
import { DocumentField } from "../DocumentField";
import { cardClass, onValue } from "../formStyles";

type Patch = Partial<ProfileForm>;

const LICENCES: {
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
  { slot: "pan", number: "pan", numberLabel: "PAN Number", fileLabel: "PAN card", maxLength: 10 },
  {
    slot: "drug-licence",
    number: "drugLicenceNo",
    numberLabel: "Drug Licence No. (D.L.)",
    fileLabel: "Drug licence",
    maxLength: 40,
  },
  {
    slot: "fssai",
    number: "fssaiNo",
    numberLabel: "FSSAI Licence No.",
    fileLabel: "FSSAI licence",
    maxLength: 40,
  },
  {
    slot: "trade-licence",
    number: "tradeLicenceNo",
    numberLabel: "Trade Licence No.",
    fileLabel: "Trade licence",
    maxLength: 40,
  },
];

export function TaxCard({
  draft,
  documents,
  terms,
  invoicePrefix,
  features,
  onChange,
}: {
  draft: ProfileForm;
  documents: ProfileDocument[];
  terms: string;
  invoicePrefix: string;
  features: {
    acceptOnlineOrders: boolean;
    selfOrderKiosk: boolean;
    looseSelling: boolean;
    lowStockAlerts: boolean;
  };
  onChange: (patch: Patch) => void;
}) {
  const certificate = documents.find((document) => document.slot === "pharmacist-certificate");
  const signature = documents.find((document) => document.slot === "signature");
  const numberError = {
    gstin: gstinProblem(draft.gstin),
    pan: panProblem(draft.pan),
  };
  return (
    <Stack className={cardClass}>
      <CardTitle>Licences</CardTitle>
      <div className="overflow-hidden rounded-sm border border-line">
        <div className="hidden grid-cols-[210px_minmax(0,1fr)_200px] gap-3 border-b border-line bg-wash-2 px-3 py-2 md:grid">
          <Text as="span" variant="caption" className="font-bold tracking-[0.06em] uppercase">
            Licence
          </Text>
          <Text as="span" variant="caption" className="font-bold tracking-[0.06em] uppercase">
            Number
          </Text>
          <Text as="span" variant="caption" className="font-bold tracking-[0.06em] uppercase">
            File
          </Text>
        </div>
        {LICENCES.map((licence) => (
          <div
            key={licence.slot}
            className="grid grid-cols-1 items-center gap-2 border-b border-line px-3 py-2.5 last:border-b-0 md:grid-cols-[210px_minmax(0,1fr)_135px]"
          >
            <Text as="span" className="text-13 font-bold">
              {licence.numberLabel}
            </Text>
            <Stack className="gap-1">
              <Input
                aria-label={licence.numberLabel}
                value={draft[licence.number]}
                maxLength={licence.maxLength}
                onChange={onValue((value) =>
                  onChange({
                    [licence.number]:
                      licence.slot === "gst" || licence.slot === "pan"
                        ? value.toUpperCase()
                        : value,
                  }),
                )}
              />
              {licence.number === "gstin" || licence.number === "pan"
                ? numberError[licence.number] && (
                    <Text role="alert" className="text-xs font-bold text-rose">
                      {numberError[licence.number]}
                    </Text>
                  )
                : null}
            </Stack>
            <DocumentField
              layout="inline"
              label={licence.fileLabel}
              accept={DOCUMENT_ACCEPT}
              file={fileOf(draft, licence.slot)}
              stored={Boolean(documents.some((document) => document.slot === licence.slot))}
              storedUrl={documents.find((document) => document.slot === licence.slot)?.url}
              contentType={
                documents.find((document) => document.slot === licence.slot)?.contentType
              }
              onFile={(file) => onChange({ files: { [licence.slot]: file } })}
            />
          </div>
        ))}
      </div>
      <Stack direction="row" wrap className="gap-x-8 gap-y-3">
        <ToggleRow
          label="Enable e-Invoicing"
          badge="New"
          on={draft.eInvoicing}
          onToggle={() => onChange({ eInvoicing: !draft.eInvoicing })}
        />
        <ToggleRow
          label="Enable TDS"
          on={draft.enableTds}
          onToggle={() => onChange({ enableTds: !draft.enableTds })}
        />
        <ToggleRow
          label="Enable TCS"
          on={draft.enableTcs}
          onToggle={() => onChange({ enableTcs: !draft.enableTcs })}
        />
      </Stack>
      <div className="grid grid-cols-1 items-center gap-3 border-t border-line pt-4 md:grid-cols-[minmax(0,1fr)_180px]">
        <Field label="Registered pharmacist (on invoice)" htmlFor="profile-pharmacist">
          <Input
            id="profile-pharmacist"
            value={draft.pharmacistName}
            maxLength={160}
            onChange={onValue((pharmacistName) => onChange({ pharmacistName }))}
          />
        </Field>
        <Stack className="gap-1.5">
          <Text as="span" className="text-xs font-bold tracking-wide text-ink-2">
            Pharmacist certificate
          </Text>
          <DocumentField
            layout="inline"
            label="Pharmacist certificate"
            accept={DOCUMENT_ACCEPT}
            file={fileOf(draft, "pharmacist-certificate")}
            stored={Boolean(certificate)}
            storedUrl={certificate?.url}
            contentType={certificate?.contentType}
            onFile={(file) => onChange({ files: { "pharmacist-certificate": file } })}
          />
        </Stack>
      </div>
      <div className="grid grid-cols-1 items-center gap-3 border-t border-line pt-4 md:grid-cols-[minmax(0,1fr)_180px]">
        <Field label="Invoice number prefix" htmlFor="profile-invoice-prefix">
          <Input id="profile-invoice-prefix" value={invoicePrefix} readOnly aria-readonly="true" />
        </Field>
        <Stack className="gap-1.5">
          <Text as="span" className="text-xs font-bold tracking-wide text-ink-2">
            Signature
          </Text>
          <DocumentField
            layout="inline"
            label="Signature"
            accept="image/jpeg,image/png,image/webp"
            stored={Boolean(signature)}
            storedUrl={signature?.url}
            contentType={signature?.contentType}
            locked
          />
        </Stack>
      </div>
      <Field label="Terms & Conditions" htmlFor="profile-terms">
        <textarea
          id="profile-terms"
          value={terms}
          readOnly
          aria-readonly="true"
          className="min-h-16 w-full resize-y rounded-sm border border-line-2 bg-wash-2 px-3 py-[9px] text-sm text-ink outline-none"
        />
      </Field>
      <Stack className="gap-1">
        <Text className="text-13 font-bold text-ink">Store features</Text>
        <Text className="text-13 text-muted">
          Online orders {yesNo(features.acceptOnlineOrders)} · Kiosk{" "}
          {yesNo(features.selfOrderKiosk)} · Loose selling {yesNo(features.looseSelling)} ·
          Low-stock alerts {yesNo(features.lowStockAlerts)}
        </Text>
      </Stack>
    </Stack>
  );
}

function yesNo(value: boolean) {
  return value ? "On" : "Off";
}

function fileOf(draft: ProfileForm, slot: DocumentSlot) {
  const file = draft.files[slot];
  return file instanceof File ? file : undefined;
}
