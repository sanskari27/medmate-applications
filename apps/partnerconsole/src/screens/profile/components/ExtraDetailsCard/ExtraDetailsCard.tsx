import { useState } from "react";
import { Button, Field, Input, Stack, Text } from "@medmate/ui";
import type { ExtraDetail, ProfileForm } from "@/libs/utils/profileUtils/model";
import { ProfileSection } from "../controls";

export function ExtraDetailsCard({
  details,
  onChange,
}: {
  details: ExtraDetail[];
  onChange: (patch: Partial<ProfileForm>) => void;
}) {
  const [label, setLabel] = useState("");
  const [value, setValue] = useState("");
  const ready = label.trim().length > 0 && value.trim().length > 0 && details.length < 20;
  function add() {
    if (!ready) return;
    onChange({ extraDetails: [...details, { label: label.trim(), value: value.trim() }] });
    setLabel("");
    setValue("");
  }
  return (
    <ProfileSection
      id="section-more"
      title="More details"
      hint="Anything else about your pharmacy, such as an MSME number or website. Up to 20."
    >
      {details.length > 0 ? (
        <ul className="m-0 list-none rounded-sm border border-line p-0">
          {details.map((detail, index) => (
            <li
              key={`${detail.label}-${index}`}
              className="flex items-center gap-3 border-b border-line px-3 py-2 last:border-b-0"
            >
              <Stack className="min-w-0 flex-1 gap-x-3 sm:flex-row">
                <Text as="span" variant="muted" className="break-words sm:w-[150px] sm:shrink-0">
                  {detail.label}
                </Text>
                <Text as="span" className="min-w-0 text-13 font-bold break-words">
                  {detail.value}
                </Text>
              </Stack>
              <Button
                type="button"
                variant="ghost"
                size="sm"
                aria-label={`Remove ${detail.label}`}
                onClick={() =>
                  onChange({ extraDetails: details.filter((_, item) => item !== index) })
                }
              >
                Remove
              </Button>
            </li>
          ))}
        </ul>
      ) : null}
      <div className="grid grid-cols-1 items-end gap-3 sm:grid-cols-[minmax(0,1fr)_minmax(0,1fr)_auto]">
        <Field label="Detail" htmlFor="profile-detail-label">
          <Input
            id="profile-detail-label"
            placeholder="MSME"
            value={label}
            maxLength={80}
            onChange={(event) => setLabel(event.target.value)}
          />
        </Field>
        <Field label="Value" htmlFor="profile-detail-value">
          <Input
            id="profile-detail-value"
            value={value}
            maxLength={200}
            onChange={(event) => setValue(event.target.value)}
          />
        </Field>
        <Button type="button" variant="line" disabled={!ready} onClick={add}>
          Add
        </Button>
      </div>
    </ProfileSection>
  );
}
