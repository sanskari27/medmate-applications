import { useState, useEffect } from "react";
import { useAppDispatch, useAppSelector } from "@/store";
import { awaitingData } from "@/libs/types/asyncState";
import {
  fetchAppSections,
  fetchCatalogCategories,
  saveAppSection,
  selectAppSectionSave,
  selectAppSections,
  selectCatalogCategories,
} from "@/store/slices/appSections";
import { Button, Heading, Stack, Text } from "@medmate/ui";

import { EmptyState } from "@/components/molecules/EmptyState";
import { SectionDialog } from "./components/SectionDialog/SectionDialog";
import {
  blankDraft,
  draftFrom,
  imageUrls,
  toSectionBody,
  type AppSection,
  type SectionDraft,
} from "@/libs/utils/appSections/model";
import { problemMessage } from "@/libs/utils/problemMessage";

export function AppSectionsPage() {
  const dispatch = useAppDispatch();
  const sections = useAppSelector(selectAppSections);
  useEffect(() => {
    void dispatch(fetchAppSections());
  }, [dispatch]);
  const categories = useAppSelector(selectCatalogCategories);
  useEffect(() => {
    void dispatch(fetchCatalogCategories());
  }, [dispatch]);
  const saved = useAppSelector(selectAppSectionSave);
  const saveSection = (arg: Parameters<typeof saveAppSection>[0]) => dispatch(saveAppSection(arg));
  const [editing, setEditing] = useState<AppSection | "new" | null>(null);
  const [dialogError, setDialogError] = useState<string | null>(null);
  const rows = sections.data?.sections ?? [];
  const nextPosition = rows.reduce((max, row) => Math.max(max, row.position), -1) + 1;

  function closeDialog() {
    setEditing(null);
    setDialogError(null);
  }

  async function save(draft: SectionDraft) {
    setDialogError(null);
    const id = editing && editing !== "new" ? editing.id : undefined;
    const result = await saveSection({ id, body: toSectionBody(draft) });
    if ("error" in result) {
      setDialogError(
        problemMessage(
          typeof result.payload === "string" ? result.payload : result.error,
          "Could not save this section",
        ),
      );
      return;
    }
    closeDialog();
  }

  return (
    <Stack className="gap-4">
      <Stack direction="row" align="center" className="justify-between gap-3">
        <div className="min-w-0">
          <Heading level={2} className="text-[18px]">
            App sections
          </Heading>
          <Text variant="muted" className="mt-0.5">
            Home rows in the mobile app, in the order shoppers see them.
          </Text>
        </div>
        <Button
          type="button"
          size="sm"
          className="shrink-0"
          onClick={() => {
            setDialogError(null);
            setEditing("new");
          }}
        >
          Add section
        </Button>
      </Stack>
      {sections.status === "failed" ? (
        <Text role="alert" className="text-[13.5px] font-bold text-rose">
          {problemMessage(sections.error, "Could not load sections")}
        </Text>
      ) : null}
      {awaitingData(sections) ? (
        <Text className="text-[13.5px] text-muted">Loading sections</Text>
      ) : null}
      {!awaitingData(sections) && sections.status !== "failed" && rows.length === 0 ? (
        <EmptyState
          title="No sections yet"
          body="Add a section and the categories that belong in that row."
        />
      ) : null}
      {!awaitingData(sections) && sections.status !== "failed" && rows.length > 0 ? (
        <div className="grid gap-4">
          {rows.map((section) => (
            <article
              key={section.id}
              className="overflow-hidden rounded-lg border border-line bg-paper shadow-sm"
            >
              <div className="flex flex-wrap items-center gap-3 px-4 py-3">
                <div className="min-w-0 flex-1">
                  <Text className="truncate text-[15px] font-bold text-ink">{section.title}</Text>
                  <Text variant="muted" className="mt-0.5">
                    Position {section.position}
                    {" · "}
                    {section.published ? "Published" : "Not published"}
                    {" · "}
                    {section.categories.length === 1
                      ? "1 category"
                      : `${section.categories.length} categories`}
                  </Text>
                </div>
                <Stack direction="row" className="gap-2">
                  <Button
                    type="button"
                    size="sm"
                    variant="line"
                    onClick={() => setEditing(section)}
                  >
                    Edit
                  </Button>
                </Stack>
              </div>
              {section.categories.length > 0 ? (
                <ul className="flex gap-2 overflow-x-auto border-t border-line px-4 py-3">
                  {section.categories.map((category) => {
                    const urls = imageUrls(category.images);
                    const cover = urls[0];
                    const extra = Math.max(0, urls.length - 1);
                    return (
                      <li
                        key={category.name}
                        className="flex shrink-0 items-center gap-2 rounded-md bg-canvas px-2 py-1.5"
                      >
                        {cover ? (
                          <img
                            src={cover}
                            alt=""
                            width={32}
                            height={32}
                            className="size-8 rounded-xs object-cover"
                          />
                        ) : null}
                        <span className="text-[13px] font-bold text-ink">{category.name}</span>
                        {extra > 0 ? (
                          <span className="text-[12px] font-bold text-muted">+{extra}</span>
                        ) : null}
                      </li>
                    );
                  })}
                </ul>
              ) : null}
            </article>
          ))}
        </div>
      ) : null}
      {editing ? (
        <SectionDialog
          section={editing === "new" ? null : editing}
          categories={categories.data?.categories ?? []}
          categoriesLoading={awaitingData(categories)}
          draft={editing === "new" ? blankDraft(nextPosition) : draftFrom(editing)}
          saving={saved.status === "loading"}
          error={dialogError}
          onClose={closeDialog}
          onSave={(draft) => void save(draft)}
        />
      ) : null}
    </Stack>
  );
}
