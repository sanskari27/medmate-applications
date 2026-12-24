import { PharmacyPin, addressFromPin } from "@/components/organisms/PharmacyPin";
import { Field, Input } from "@medmate/ui";
import type { ProfileForm } from "@/libs/utils/profileUtils/model";
import { choiceOptions, REGIONS } from "@/screens/profile/model/options";
import { ProfileSection, ProfileSelect } from "../controls";
import { areaClass, onValue } from "../formStyles";

export function LocationCard({
  draft,
  onChange,
}: {
  draft: ProfileForm;
  onChange: (patch: Partial<ProfileForm>) => void;
}) {
  return (
    <ProfileSection
      id="section-location"
      title="Location"
      hint="A new pin on the map fills only the address fields that are empty."
    >
      <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
        <div className="grid grid-cols-2 content-start gap-3.5">
          <Field label="Billing address" htmlFor="profile-address" className="col-span-2">
            <textarea
              id="profile-address"
              value={draft.address}
              maxLength={300}
              rows={4}
              onChange={onValue((address) => onChange({ address }))}
              className={areaClass}
            />
          </Field>
          <Field label="State" htmlFor="profile-state" className="col-span-2">
            <ProfileSelect
              id="profile-state"
              value={draft.state}
              options={choiceOptions(REGIONS)}
              onChange={(state) => onChange({ state })}
            />
          </Field>
          <Field label="City" htmlFor="profile-city">
            <Input
              id="profile-city"
              value={draft.city}
              maxLength={80}
              onChange={onValue((city) => onChange({ city }))}
            />
          </Field>
          <Field label="Pincode" htmlFor="profile-pincode">
            <Input
              id="profile-pincode"
              value={draft.pincode}
              inputMode="numeric"
              maxLength={6}
              onChange={onValue((pincode) => onChange({ pincode }))}
            />
          </Field>
        </div>
        <PharmacyPin
          latitude={draft.latitude}
          longitude={draft.longitude}
          onPin={(pin) =>
            onChange({
              latitude: pin.latitude,
              longitude: pin.longitude,
              ...addressFromPin(draft, pin, REGIONS),
            })
          }
        />
      </div>
    </ProfileSection>
  );
}
