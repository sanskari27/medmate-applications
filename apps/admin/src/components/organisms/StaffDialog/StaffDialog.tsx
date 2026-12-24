import { useState } from "react";
import { Button, Field, Input, PhoneInput, Stack } from "@medmate/ui";
import { ModalDialog } from "@/components/molecules/ModalDialog";
import { Notice } from "@/components/molecules/Notice";
import {
  isStaffRole,
  roleLabel,
  STAFF_ROLES,
  type StaffRole,
  type StaffRow,
} from "@/libs/utils/users/model";

export type StaffDraft = {
  displayName: string;
  phone: string;
  email: string;
  subtypes: StaffRole[];
  reason: string;
  /** Always true for somebody new. */
  rolesChanged: boolean;
};

const TEXTS = {
  person: { title: "Add a person", confirm: "Add person" },
  admin: { title: "Add an admin", confirm: "Ask to add admin" },
  own: { title: "Change name", confirm: "Save name" },
};

function sorted(roles: string[]) {
  return STAFF_ROLES.filter((role) => roles.includes(role));
}

/**
 * Adds a person or an admin, or changes the name and the roles of `member`. With "own" it changes
 * only the name, because nobody changes their own roles.
 */
export function StaffDialog({
  member,
  kind,
  saving,
  error,
  onClose,
  onSave,
}: {
  member?: StaffRow;
  kind: "person" | "admin" | "own";
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onSave: (draft: StaffDraft) => void;
}) {
  const [displayName, setDisplayName] = useState(member?.displayName ?? "");
  const [phone, setPhone] = useState("");
  const [email, setEmail] = useState("");
  const [reason, setReason] = useState("");
  const [roles, setRoles] = useState<StaffRole[]>(() => (member?.roles ?? []).filter(isStaffRole));
  const [localError, setLocalError] = useState<string | null>(null);
  const message = localError ?? error;
  const subtypes = sorted(roles);
  const rolesChanged = !member || String(subtypes) !== String(sorted(member.roles));
  // An admin holds every right already, and can also be a pharmacist.
  const choices: readonly StaffRole[] =
    kind === "person" ? STAFF_ROLES : kind === "admin" && member ? ["pharmacist"] : [];
  const askReason = member ? rolesChanged : kind === "admin";

  function typed<Value>(set: (value: Value) => void) {
    return (value: Value) => {
      setLocalError(null);
      set(value);
    };
  }

  function problem() {
    if (!displayName.trim()) return "Write the name";
    if (!member && !/^[0-9]{10}$/.test(phone)) return "Enter an Indian mobile number";
    if (!member && !/^\S+@\S+\.\S+$/.test(email.trim())) return "Enter an email address";
    if (kind === "person" && subtypes.length === 0) return "Choose a role";
    if (askReason && !reason.trim()) {
      return member ? "Write why the roles change" : "Write why this admin is needed";
    }
    return null;
  }

  function save() {
    const wrong = problem();
    setLocalError(wrong);
    if (wrong) return;
    onSave({
      displayName: displayName.trim(),
      phone,
      email: email.trim(),
      subtypes,
      reason: reason.trim(),
      rolesChanged,
    });
  }

  const text =
    member && kind !== "own"
      ? { title: `Change roles of ${member.displayName ?? "this person"}`, confirm: "Save roles" }
      : TEXTS[kind];

  return (
    <ModalDialog title={text.title} titleId="staff-dialog-title" locked={saving} onClose={onClose}>
      {/* Not a <form>: Enter in a field must not change what a person may do. */}
      <div className="grid gap-4">
        {member ? null : (
          <Notice tone="info">
            {kind === "admin"
              ? "Another admin must agree before the account exists. If you are the only active admin, it is created after 24 hours."
              : "They get an email that says how to sign in."}
          </Notice>
        )}
        <Field label="Name" htmlFor="staff-name">
          <Input
            id="staff-name"
            autoComplete="off"
            autoFocus
            maxLength={80}
            value={displayName}
            onChange={(event) => typed(setDisplayName)(event.target.value)}
          />
        </Field>
        {member ? null : (
          <>
            <Field label="Mobile" htmlFor="staff-phone" hint="Indian mobile number">
              <PhoneInput id="staff-phone" value={phone} onChange={typed(setPhone)} />
            </Field>
            <Field label="Email address" htmlFor="staff-email">
              <Input
                id="staff-email"
                type="email"
                autoComplete="off"
                maxLength={254}
                value={email}
                onChange={(event) => typed(setEmail)(event.target.value)}
              />
            </Field>
          </>
        )}
        {choices.length ? (
          <fieldset className="grid gap-2 border-0 p-0">
            <legend className="mb-1 text-[13px] font-bold text-dark">Roles</legend>
            {choices.map((role) => (
              <label key={role} className="flex items-center gap-2 text-[13.5px] text-ink">
                <input
                  type="checkbox"
                  checked={roles.includes(role)}
                  className="size-4 accent-mid"
                  onChange={() =>
                    typed(setRoles)(
                      roles.includes(role)
                        ? roles.filter((item) => item !== role)
                        : [...roles, role],
                    )
                  }
                />
                {roleLabel(role)}
              </label>
            ))}
          </fieldset>
        ) : null}
        {askReason ? (
          <Field label="Reason" htmlFor="staff-reason">
            <Input
              id="staff-reason"
              autoComplete="off"
              maxLength={500}
              value={reason}
              onChange={(event) => typed(setReason)(event.target.value)}
            />
          </Field>
        ) : null}
        {message ? <Notice tone="bad">{message}</Notice> : null}
        <Stack direction="row" className="justify-end gap-2">
          <Button type="button" variant="ghost" disabled={saving} onClick={onClose}>
            Cancel
          </Button>
          <Button type="button" disabled={saving} onClick={save}>
            {text.confirm}
          </Button>
        </Stack>
      </div>
    </ModalDialog>
  );
}
