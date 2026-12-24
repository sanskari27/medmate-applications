import {
  gstinProblem,
  panProblem,
  type ProfileDocument,
  type ProfileForm,
} from "@/libs/utils/profileUtils/model";
import { DOCUMENT_ACCEPT, LICENCES } from "@/screens/profile/model/options";
import { Field, Input, Stack, Text } from "@medmate/ui";
import { ProfileSection, ToggleRow } from "../controls";
import { DocumentField } from "../DocumentField";
import { onValue } from "../formStyles";

type Patch = Partial<ProfileForm>;

export function TaxCard({
  draft,
  documents,
  onChange,
}: {
  draft: ProfileForm;
  documents: ProfileDocument[];
  onChange: (patch: Patch) => void;
}) {
  const certificate = documents.find((document) => document.slot === "pharmacist-certificate");
  const numberError = {
    gstin: gstinProblem(draft.gstin),
    pan: panProblem(draft.pan),
  };
  return (
    <ProfileSection
      id="section-licences"
      title="Licences & tax"
      hint="Changes to licences or the pharmacist are sent for review. Your pharmacy keeps working while we check them."
    >
      <div className="overflow-hidden rounded-sm border border-line">
        <div className="hidden grid-cols-[150px_minmax(0,1fr)_240px] gap-3 border-b border-line bg-wash-2 px-3 py-2 md:grid">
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
            className="grid grid-cols-1 items-center gap-x-3 gap-y-2 border-b border-line px-3 py-2.5 last:border-b-0 md:grid-cols-[150px_minmax(0,1fr)_240px]"
          >
            <Text as="span" className="text-13 font-bold">
              {licence.numberLabel}
            </Text>
            <Stack className="gap-1">
              <Input
                id={`profile-${licence.number}`}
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
              file={draft.files[licence.slot]}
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
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3 sm:gap-8">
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
      </div>
      <div className="grid grid-cols-1 items-start gap-3 border-t border-line pt-4 md:grid-cols-[minmax(0,1fr)_252px]">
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
            file={draft.files["pharmacist-certificate"]}
            stored={Boolean(certificate)}
            storedUrl={certificate?.url}
            contentType={certificate?.contentType}
            onFile={(file) => onChange({ files: { "pharmacist-certificate": file } })}
          />
        </Stack>
      </div>
    </ProfileSection>
  );
}
