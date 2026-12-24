import { displayPhone } from "@/libs/utils/phoneUtils";
import { Field, Input } from "@medmate/ui";
import type { ProfileForm } from "@/libs/utils/profileUtils/model";
import { CategoryFields } from "../CategoryFields";
import { ProfileSection } from "../controls";
import { onValue } from "../formStyles";

export function BusinessCard({
  draft,
  phone,
  onChange,
}: {
  draft: ProfileForm;
  phone: string;
  onChange: (patch: Partial<ProfileForm>) => void;
}) {
  return (
    <ProfileSection id="section-business" title="Business">
      <div className="grid grid-cols-1 gap-3.5 md:grid-cols-2">
        <Field label="Business name *" htmlFor="profile-name">
          <Input
            id="profile-name"
            value={draft.name}
            maxLength={160}
            onChange={onValue((name) => onChange({ name }))}
          />
        </Field>
        <Field label="Tagline" htmlFor="profile-tagline">
          <Input
            id="profile-tagline"
            value={draft.tagline}
            maxLength={160}
            onChange={onValue((tagline) => onChange({ tagline }))}
          />
        </Field>
        <Field
          label="Phone"
          htmlFor="profile-phone"
          hint="Login uses this number, so it cannot be changed."
        >
          <Input
            id="profile-phone"
            value={phone.trim() ? displayPhone(phone) : ""}
            readOnly
            aria-readonly="true"
            className="bg-wash-2"
          />
        </Field>
        <Field label="Email" htmlFor="profile-email">
          <Input
            id="profile-email"
            value={draft.email}
            maxLength={160}
            onChange={onValue((email) => onChange({ email }))}
          />
        </Field>
      </div>
      <CategoryFields draft={draft} onChange={onChange} />
    </ProfileSection>
  );
}
