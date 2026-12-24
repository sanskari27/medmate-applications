import { useState } from "react";
import { Text } from "@medmate/ui";
import { DocumentPreview } from "@/components/molecules/DocumentPreview";
import { FilterTabs } from "@/components/molecules/Filters";
import { Section } from "@/components/molecules/Section";
import { slotLabel, type RiderDetail } from "@/libs/utils/riders/model";
import { useAppDispatch } from "@/store";
import { readRiderFile } from "@/store/slices/riders";

export function RiderDocuments({ rider }: { rider: RiderDetail }) {
  const dispatch = useAppDispatch();
  const slots = Object.keys(rider.documents);
  const [picked, setPicked] = useState<string | null>(null);
  const slot = picked ?? slots[0];
  const url = slot ? rider.documents[slot] : null;
  const file = (key: string, label: string) => (
    <DocumentPreview
      fileKey={key}
      label={label}
      load={() => dispatch(readRiderFile(key)).unwrap()}
    />
  );

  return (
    <>
      <Section title="Geotagged photos">
        {rider.photos.length === 0 ? (
          <Text className="text-[13.5px] text-muted">No photos were stored.</Text>
        ) : (
          <div className="grid gap-4">
            {rider.photos.map((photo) => (
              <figure key={photo.id} className="m-0 grid gap-1.5">
                <figcaption className="text-[13px] text-muted">
                  Photo {photo.id.slice(0, 8)} · {photo.latitude.toFixed(5)},{" "}
                  {photo.longitude.toFixed(5)}
                </figcaption>
                {file(photo.url, "Rider photo")}
              </figure>
            ))}
          </div>
        )}
      </Section>
      <Section title="Documents">
        {slots.length === 0 ? (
          <Text className="text-[13.5px] text-muted">No documents were stored.</Text>
        ) : (
          <div className="grid gap-3">
            <FilterTabs
              label="Document"
              value={slot!}
              options={slots.map((value) => ({ value, label: slotLabel(value) }))}
              onChange={setPicked}
            />
            {!slot ? null : url ? (
              <div key={url}>{file(url, slotLabel(slot))}</div>
            ) : (
              <Text className="text-[13.5px] text-muted">
                No file is stored for {slotLabel(slot)}.
              </Text>
            )}
          </div>
        )}
      </Section>
    </>
  );
}
