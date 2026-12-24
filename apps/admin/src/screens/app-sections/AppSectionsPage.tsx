import { useState } from "react";
import { Button, Text } from "@medmate/ui";
import { EmptyState } from "@/components/molecules/EmptyState";
import { Loaded } from "@/components/molecules/PageStates";
import { RightHolders } from "@/components/molecules/RightHolders";
import { Section } from "@/components/molecules/Section";
import { StatusPill } from "@/components/molecules/StatusPill";
import { Page } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useLoad } from "@/libs/hooks/useLoad";
import {
  blankDraft,
  draftFrom,
  imageUrls,
  toSectionBody,
  type AppSection,
  type SectionDraft,
} from "@/libs/utils/appSections/model";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  fetchAppSections,
  saveAppSection,
  selectAppSectionSave,
  selectAppSections,
} from "@/store/slices/appSections";
import { useCan } from "@/store/slices/auth";
import { SectionDialog } from "./components/SectionDialog/SectionDialog";

export function AppSectionsPage() {
  const editor = useCan()("catalog:act");
  const dispatch = useAppDispatch();
  const sections = useAppSelector(selectAppSections);
  const saved = useAppSelector(selectAppSectionSave);
  const reload = useLoad(() => dispatch(fetchAppSections()));
  const [editing, setEditing] = useState<AppSection | "new" | null>(null);
  const { error, notice, run, clear } = useAction("Could not save this section");
  const rows = sections.data?.sections ?? [];
  const nextPosition = rows.reduce((max, row) => Math.max(max, row.position), -1) + 1;

  function edit(section: AppSection | "new") {
    clear();
    setEditing(section);
  }

  async function save(draft: SectionDraft) {
    const id = editing && editing !== "new" ? editing.id : undefined;
    const done = await run(
      () => dispatch(saveAppSection({ id, body: toSectionBody(draft) })).unwrap(),
      "The section is saved.",
    );
    if (done) setEditing(null);
  }

  return (
    <Page
      title="App sections"
      sub="Home rows in the mobile app, in the order shoppers see them."
      notice={notice}
      actions={editor ? <Button onClick={() => edit("new")}>Add section</Button> : null}
    >
      <Loaded
        state={sections}
        loading="Loading sections"
        failed="Could not load sections"
        onRetry={reload}
      >
        {() =>
          rows.length === 0 ? (
            <EmptyState
              title="No sections yet"
              body={
                editor ? (
                  "Add a section and the categories that belong in that row."
                ) : (
                  <RightHolders what="Adding a section" right="catalog:act" />
                )
              }
            />
          ) : (
            <div className="grid gap-4">
              {rows.map((section) => (
                <Section
                  key={section.id}
                  title={section.title}
                  action={
                    <span className="flex items-center gap-3">
                      <StatusPill
                        tone={section.published ? "good" : "quiet"}
                        label={section.published ? "Published" : "Not published"}
                      />
                      {editor ? (
                        <Button
                          type="button"
                          size="sm"
                          variant="line"
                          aria-label={`Edit ${section.title}`}
                          onClick={() => edit(section)}
                        >
                          Edit
                        </Button>
                      ) : null}
                    </span>
                  }
                >
                  <Text variant="muted">
                    Position {section.position}
                    {" · "}
                    {section.categories.length === 1
                      ? "1 category"
                      : `${section.categories.length} categories`}
                  </Text>
                  {section.categories.length > 0 ? (
                    <ul className="flex gap-2 overflow-x-auto pt-3">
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
                            {cover ? null : (
                              <span className="rounded-md bg-amber-bg px-1.5 py-0.5 text-[12px] font-bold text-ink">
                                No image, hidden in the app
                              </span>
                            )}
                            {extra > 0 ? (
                              <span className="text-[12px] font-bold text-muted">+{extra}</span>
                            ) : null}
                          </li>
                        );
                      })}
                    </ul>
                  ) : null}
                </Section>
              ))}
            </div>
          )
        }
      </Loaded>
      {editing ? (
        <SectionDialog
          section={editing === "new" ? null : editing}
          draft={editing === "new" ? blankDraft(nextPosition) : draftFrom(editing)}
          saving={saved.status === "loading"}
          error={error}
          onClose={() => setEditing(null)}
          onSave={(draft) => void save(draft)}
        />
      ) : null}
    </Page>
  );
}
