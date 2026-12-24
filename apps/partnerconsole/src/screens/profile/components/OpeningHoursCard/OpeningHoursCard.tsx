import { OpeningHoursFields } from "@/components/organisms/OpeningHours";
import type { ProfileForm } from "@/libs/utils/profileUtils/model";
import { cardClass } from "../formStyles";

export function OpeningHoursCard({
  draft,
  onChange,
}: {
  draft: ProfileForm;
  onChange: (patch: Partial<ProfileForm>) => void;
}) {
  return (
    <section id="section-hours" tabIndex={-1} aria-label="Opening hours" className={cardClass}>
      <OpeningHoursFields
        hours={draft.openingHours}
        onChange={(openingHours) => onChange({ openingHours, includeOpeningHours: true })}
      />
    </section>
  );
}
