import { OpeningHoursFields } from "@/components/organisms/OpeningHours";
import { Stack } from "@medmate/ui";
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
    <Stack className={cardClass}>
      <OpeningHoursFields
        hours={draft.openingHours}
        onChange={(openingHours) => onChange({ openingHours, includeOpeningHours: true })}
      />
    </Stack>
  );
}
