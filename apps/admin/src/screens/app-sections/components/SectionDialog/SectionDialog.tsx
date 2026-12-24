import { useEffect, useId, useState, type FormEvent } from "react";
import { Button, Field, Heading, Input, Text } from "@medmate/ui";
import { ModalDialog } from "@/components/molecules/ModalDialog";
import { Notice } from "@/components/molecules/Notice";
import { useDialogClose } from "@/libs/hooks/useDialog";
import { appSectionsService } from "@/services/appSections";
import { problemMessage } from "@/libs/utils/problemMessage";
import {
  blankCategory,
  imageUrls,
  sectionProblem,
  type AppSection,
  type DraftCategory,
  type SectionDraft,
} from "@/libs/utils/appSections/model";
import { CategoryPicker } from "../CategoryPicker/CategoryPicker";
import { TilePreview } from "../TilePreview/TilePreview";

type Props = {
  section: AppSection | null;
  draft: SectionDraft;
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onSave: (draft: SectionDraft) => void;
};

export function SectionDialog(props: Props) {
  const titleId = useId();
  return (
    <ModalDialog
      title={props.section ? "Edit section" : "Add section"}
      titleId={titleId}
      width="wide"
      locked={props.saving}
      onClose={props.onClose}
    >
      <SectionForm {...props} />
    </ModalDialog>
  );
}

function SectionForm({ draft, saving, error, onSave }: Props) {
  const close = useDialogClose();
  const [current, setCurrent] = useState(draft);
  const [localError, setLocalError] = useState<string | null>(null);
  const [shelf, setShelf] = useState<"loading" | "ready" | "empty" | "failed">("loading");
  const [shelfError, setShelfError] = useState<string | null>(null);
  const message = localError ?? error ?? shelfError;

  useEffect(() => {
    let cancelled = false;
    void appSectionsService
      .categories()
      .then((body) => {
        if (cancelled) return;
        setShelf(body.categories.length === 0 ? "empty" : "ready");
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        setShelf("failed");
        setShelfError(problemMessage(cause, "Could not load categories"));
      });
    return () => {
      cancelled = true;
    };
  }, []);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const problem = sectionProblem(current);
    if (problem) {
      setLocalError(problem);
      return;
    }
    onSave(current);
  }

  function updateCategory(key: string, category: DraftCategory) {
    setLocalError(null);
    setCurrent((value) => ({
      ...value,
      categories: value.categories.map((item) => (item.key === key ? category : item)),
    }));
  }

  return (
    <form className="grid gap-5" onSubmit={submit}>
      <Text variant="muted">Name, position, and the categories shown in this home row.</Text>
      <div className="grid gap-4 sm:grid-cols-[minmax(0,1fr)_7.5rem]">
        <Field label="Name" htmlFor="section-name" hint="Shown as the section heading in the app">
          <Input
            id="section-name"
            name="title"
            autoFocus
            required
            value={current.title}
            onChange={(event) => {
              setLocalError(null);
              setCurrent((value) => ({ ...value, title: event.target.value }));
            }}
          />
        </Field>
        <Field label="Position" htmlFor="section-position" hint="Lower is first">
          <Input
            id="section-position"
            name="position"
            inputMode="numeric"
            required
            value={current.position}
            onChange={(event) => {
              setLocalError(null);
              setCurrent((value) => ({ ...value, position: event.target.value }));
            }}
          />
        </Field>
      </div>
      <div className="flex items-center gap-2">
        <input
          id="section-published"
          name="published"
          type="checkbox"
          className="size-4 accent-mid"
          checked={current.published}
          onChange={(event) => {
            setLocalError(null);
            setCurrent((value) => ({ ...value, published: event.target.checked }));
          }}
        />
        <label htmlFor="section-published" className="text-[13.5px] text-ink">
          Published
        </label>
      </div>
      <section className="grid gap-3">
        <div className="flex flex-wrap items-end justify-between gap-2">
          <div>
            <Heading level={3} className="text-[15px]">
              Categories
            </Heading>
            <Text variant="muted" className="mt-0.5">
              A category is a name and an image. The app hides a category without one.
            </Text>
          </div>
          <Button
            type="button"
            size="sm"
            variant="line"
            onClick={() => {
              setLocalError(null);
              setCurrent((value) => ({
                ...value,
                categories: [...value.categories, blankCategory()],
              }));
            }}
          >
            Add category
          </Button>
        </div>
        {current.categories.map((category, index) => (
          <CategoryFields
            key={category.key}
            index={index}
            category={category}
            taken={current.categories
              .filter((item) => item.key !== category.key)
              .map((item) => item.name)}
            pickerDisabled={shelf !== "ready"}
            removable={current.categories.length > 1}
            onChange={(next) => updateCategory(category.key, next)}
            onRemove={() => {
              setLocalError(null);
              setCurrent((value) => ({
                ...value,
                categories: value.categories.filter((item) => item.key !== category.key),
              }));
            }}
          />
        ))}
        {shelf === "empty" ? (
          <Text className="text-[13px] text-muted">
            Add a category on a catalog product before creating a section.
          </Text>
        ) : null}
      </section>
      {message ? <Notice tone="bad">{message}</Notice> : null}
      <div className="flex flex-wrap justify-end gap-2">
        <Button type="button" variant="ghost" disabled={saving} onClick={close}>
          Cancel
        </Button>
        <Button type="submit" disabled={saving || shelf !== "ready"}>
          Save section
        </Button>
      </div>
    </form>
  );
}

function CategoryFields({
  index,
  category,
  taken,
  pickerDisabled,
  removable,
  onChange,
  onRemove,
}: {
  index: number;
  category: DraftCategory;
  taken: string[];
  pickerDisabled: boolean;
  removable: boolean;
  onChange: (category: DraftCategory) => void;
  onRemove: () => void;
}) {
  const imagesId = `section-category-images-${category.key}`;

  return (
    <div className="grid gap-3 border-t border-line pt-3">
      <div className="flex items-start gap-3">
        <span
          aria-hidden
          className="mt-8 grid size-6 shrink-0 place-items-center rounded-full bg-wash text-[12.5px] font-bold text-mid"
        >
          {index + 1}
        </span>
        <CategoryPicker
          value={category.name}
          taken={taken}
          disabled={pickerDisabled}
          onChange={(name) => onChange({ ...category, name })}
        />
        {removable ? (
          <Button type="button" size="sm" variant="ghost" className="mt-7" onClick={onRemove}>
            Remove
          </Button>
        ) : null}
      </div>
      <fieldset
        className="grid gap-2 border-0 p-0 pl-9"
        aria-label={`Image URLs for category ${index + 1}`}
      >
        <legend className="text-[12.5px] font-bold text-ink-2">Image URLs</legend>
        {category.images.map((url, imageIndex) => {
          const inputId = `${imagesId}-${imageIndex}`;
          return (
            <div key={inputId} className="flex items-end gap-2">
              <Field
                className="min-w-0 flex-1"
                label={`Image URL ${imageIndex + 1}`}
                htmlFor={inputId}
              >
                <Input
                  id={inputId}
                  name={inputId}
                  type="url"
                  inputMode="url"
                  maxLength={500}
                  autoCapitalize="none"
                  autoCorrect="off"
                  spellCheck={false}
                  value={url}
                  onChange={(event) => {
                    const images = category.images.slice();
                    images[imageIndex] = event.target.value;
                    onChange({ ...category, images });
                  }}
                />
              </Field>
              <Button
                type="button"
                size="sm"
                variant="ghost"
                className="mb-1"
                onClick={() =>
                  onChange({
                    ...category,
                    images: category.images.filter((_, index) => index !== imageIndex),
                  })
                }
              >
                Remove image
              </Button>
            </div>
          );
        })}
        <Button
          type="button"
          size="sm"
          variant="line"
          className="justify-self-start"
          onClick={() => onChange({ ...category, images: [...category.images, ""] })}
        >
          Add image URL
        </Button>
        <Text variant="caption">Paste a link for each image. The app shows the first one.</Text>
        <TilePreview name={category.name} url={imageUrls(category.images)[0]} />
      </fieldset>
    </div>
  );
}
