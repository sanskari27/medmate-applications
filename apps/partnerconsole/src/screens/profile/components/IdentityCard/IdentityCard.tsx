import { Box, Heading, Stack, Text } from "@medmate/ui";
import { TonePill } from "@/components/molecules/TonePill/TonePill";
import { displayPhone } from "@/libs/utils/phoneUtils";
import type { ProfileDocument, ProfileForm } from "@/libs/utils/profileUtils/model";
import { IMAGE_ACCEPT, LICENCES } from "@/screens/profile/model/options";
import { DocumentField } from "../DocumentField";

export function IdentityCard({
  draft,
  phone,
  documents,
  onChange,
}: {
  draft: ProfileForm;
  phone: string;
  documents: ProfileDocument[];
  onChange: (patch: Partial<ProfileForm>) => void;
}) {
  const logo = documents.find((document) => document.slot === "logo");
  const banner = documents.find((document) => document.slot === "banner");
  const added = LICENCES.filter(
    ({ slot, number }) =>
      draft[number].trim() &&
      (draft.files[slot] || documents.some((document) => document.slot === slot)),
  ).length;
  const place = [draft.city.trim(), phone.trim() && displayPhone(phone)].filter(Boolean);
  return (
    <Box className="overflow-hidden rounded-md border border-line bg-paper shadow-sm">
      <DocumentField
        label="Store banner"
        layout="banner"
        accept={IMAGE_ACCEPT}
        file={draft.files.banner}
        stored={Boolean(banner) && !draft.removeBanner}
        storedUrl={banner?.url}
        contentType={banner?.contentType}
        onFile={(file) => onChange({ removeBanner: false, files: { banner: file } })}
        onRemove={() => onChange({ removeBanner: true, files: { banner: undefined } })}
      />
      <Stack direction="row" wrap className="gap-x-4 gap-y-3 px-[18px] pb-4">
        <DocumentField
          label="Logo"
          layout="logo"
          accept={IMAGE_ACCEPT}
          file={draft.files.logo}
          stored={Boolean(logo) && !draft.removeLogo}
          storedUrl={logo?.url}
          contentType={logo?.contentType}
          onFile={(file) => onChange({ removeLogo: false, files: { logo: file } })}
          onRemove={() => onChange({ removeLogo: true, files: { logo: undefined } })}
        />
        <Stack className="min-w-0 flex-1 basis-[180px] gap-1 pt-3">
          <Heading level={2} className="text-xl break-words">
            {draft.name.trim() || "Your pharmacy"}
          </Heading>
          <Text variant="muted">{place.join(" · ")}</Text>
        </Stack>
        <Box className="pt-3">
          <TonePill tone={added === LICENCES.length ? "green" : "gray"}>
            {added} of {LICENCES.length} licences added
          </TonePill>
        </Box>
      </Stack>
    </Box>
  );
}
