import { useState } from "react";
import { Button, Field, Input, Stack, Text } from "@medmate/ui";
import { DocumentPreview } from "@/components/molecules/DocumentPreview";
import { ModalDialog } from "@/components/molecules/ModalDialog";
import { Notice } from "@/components/molecules/Notice";
import { FactList, Section } from "@/components/molecules/Section";
import { displayDateTime } from "@/libs/utils/dateUtils";
import { nameOf, type StaffPerson } from "@/libs/utils/users/model";
import { usersService } from "@/services/users";

const MAX_BYTES = 6 * 1024 * 1024;

export function RegistrationSection({
  data: { person, registration },
  onEdit,
}: {
  data: StaffPerson;
  /** Without it the person only reads. */
  onEdit?: () => void;
}) {
  const [proof, setProof] = useState(false);
  return (
    <Section
      title="Pharmacist registration"
      action={
        onEdit ? (
          <Button type="button" size="sm" variant="line" onClick={onEdit}>
            {registration ? "Change registration" : "Record registration"}
          </Button>
        ) : null
      }
    >
      {registration ? (
        <div className="grid justify-items-start gap-3">
          <FactList
            columns={3}
            items={[
              ["Registration number", registration.number],
              ["Council", registration.council],
              ["Valid until", displayDateTime(registration.validUntil)],
            ]}
          />
          {proof ? (
            <div className="w-full">
              <DocumentPreview
                fileKey={`${person.id}/${registration.recordedAt}`}
                label={`Registration proof of ${nameOf(person)}`}
                load={() => usersService.proof(person.id)}
              />
            </div>
          ) : (
            // Only on a press: the server writes down each view.
            <Button type="button" size="sm" variant="line" onClick={() => setProof(true)}>
              Show proof
            </Button>
          )}
        </div>
      ) : (
        <Text className="text-[13.5px] text-muted">No registration is recorded.</Text>
      )}
    </Section>
  );
}

export function RegistrationDialog({
  stored,
  saving,
  error,
  onClose,
  onSave,
}: {
  stored: StaffPerson["registration"];
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onSave: (body: FormData) => void;
}) {
  const [number, setNumber] = useState(stored?.number ?? "");
  const [council, setCouncil] = useState(stored?.council ?? "");
  const [validUntil, setValidUntil] = useState(stored?.validUntil ?? "");
  const [file, setFile] = useState<File | null>(null);
  const [localError, setLocalError] = useState<string | null>(null);
  const message = localError ?? error;

  function problem() {
    if (!number.trim() || !council.trim() || !validUntil) {
      return "Enter the number, the council and the date";
    }
    if (!file) return stored ? null : "Add the proof file";
    return file.size > MAX_BYTES ? "The file can be up to 6 MB" : null;
  }

  function save() {
    const wrong = problem();
    setLocalError(wrong);
    if (wrong) return;
    const body = new FormData();
    body.set("number", number.trim());
    body.set("council", council.trim());
    body.set("validUntil", validUntil);
    if (file) body.set("proof", file);
    onSave(body);
  }

  const fields = [
    ["registration-number", "Registration number", "text", number, setNumber],
    ["registration-council", "Council", "text", council, setCouncil],
    ["registration-until", "Valid until", "date", validUntil, setValidUntil],
  ] as const;

  return (
    <ModalDialog
      title="Pharmacist registration"
      titleId="registration-title"
      locked={saving}
      onClose={onClose}
    >
      <div className="grid gap-4">
        {fields.map(([id, label, type, value, set]) => (
          <Field key={id} label={label} htmlFor={id}>
            <Input
              id={id}
              type={type}
              maxLength={80}
              value={value}
              onChange={(event) => {
                setLocalError(null);
                set(event.target.value);
              }}
            />
          </Field>
        ))}
        <Field
          label="Proof file"
          htmlFor="registration-proof"
          hint={`PDF, JPEG, PNG or WebP, up to 6 MB.${stored ? " Leave empty to keep the stored file." : ""}`}
        >
          <input
            id="registration-proof"
            type="file"
            accept="application/pdf,image/jpeg,image/png,image/webp"
            className="text-[13.5px]"
            onChange={(event) => {
              setLocalError(null);
              setFile(event.target.files?.[0] ?? null);
            }}
          />
        </Field>
        {message ? <Notice tone="bad">{message}</Notice> : null}
        <Stack direction="row" className="justify-end gap-2">
          <Button type="button" variant="ghost" disabled={saving} onClick={onClose}>
            Cancel
          </Button>
          <Button type="button" disabled={saving} onClick={save}>
            Save registration
          </Button>
        </Stack>
      </div>
    </ModalDialog>
  );
}
