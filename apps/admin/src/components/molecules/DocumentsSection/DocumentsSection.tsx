import { useState } from "react";
import { Text } from "@medmate/ui";
import { DocumentPreview } from "../DocumentPreview";
import { FilterTabs } from "../Filters";
import { Section } from "../Section";
import type { OwnerDocument } from "@/libs/types/pharmacy";
import { slotLabel } from "@/libs/utils/pharmacy/ownerModel";

/** The stored documents of a pharmacy, one at a time. */
export function DocumentsSection({
  documents,
  load,
}: {
  documents: OwnerDocument[];
  load: (url: string) => Promise<Blob>;
}) {
  const [slot, setSlot] = useState("");
  const selected = documents.find((document) => document.slot === slot) ?? documents[0];
  return (
    <Section title="Documents">
      {selected ? (
        <div className="grid gap-3">
          <FilterTabs
            label="Document"
            value={selected.slot}
            options={documents.map((document) => ({
              value: document.slot,
              label: slotLabel(document.slot),
            }))}
            onChange={setSlot}
          />
          <DocumentPreview
            fileKey={selected.url}
            label={slotLabel(selected.slot)}
            contentType={selected.contentType}
            load={() => load(selected.url)}
          />
        </div>
      ) : (
        <Text className="text-[13.5px] text-muted">No documents were stored.</Text>
      )}
    </Section>
  );
}
