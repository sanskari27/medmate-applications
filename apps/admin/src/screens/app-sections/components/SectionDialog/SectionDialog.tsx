import { useState, type FormEvent } from "react";
import { Button, Field, Heading, Input, inputVariants, Stack, Text } from "@medmate/ui";
import { DialogClose, useModalDialog } from "@/libs/hooks/useDialog";
import {
  blankCategory,
  sectionProblem,
  type AppSection,
  type DraftCategory,
  type SectionDraft,
} from "@/libs/utils/appSections/model";

const dialogClass =
  "m-auto max-h-[min(92dvh,860px)] w-[min(920px,calc(100%-2rem))] overflow-hidden overscroll-contain rounded-xl border-0 bg-paper p-0 text-ink shadow-pop open:flex open:flex-col backdrop:overflow-hidden backdrop:bg-[rgba(13,32,21,0.5)] backdrop:backdrop-blur-[3px] backdrop:overscroll-contain";

export function SectionDialog({
  section,
  categories,
  categoriesLoading,
  draft,
  saving,
  error,
  onClose,
  onSave,
}: {
  section: AppSection | null;
  categories: string[];
  categoriesLoading: boolean;
  draft: SectionDraft;
  saving: boolean;
  error: string | null;
  onClose: () => void;
  onSave: (draft: SectionDraft) => void;
}) {
  const creating = section == null;
  const dialogRef = useModalDialog(onClose);
  const [current, setCurrent] = useState(draft);
  const [localError, setLocalError] = useState<string | null>(null);
  const message = localError ?? error;

  function close() {
    const dialog = dialogRef.current;
    if (!dialog || typeof dialog.close !== "function") {
      onClose();
      return;
    }
    dialog.close();
    if (dialog.open) onClose();
  }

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
    <dialog ref={dialogRef} aria-labelledby="section-dialog-title" className={dialogClass}>
      <div aria-hidden className="h-1.5 w-full shrink-0 bg-mid" />
      <DialogClose.Provider value={close}>
        <form className="flex min-h-0 flex-1 flex-col" onSubmit={submit}>
          <header className="flex items-start justify-between gap-3 border-b border-line px-5 py-4">
            <div className="min-w-0">
              <Heading id="section-dialog-title" level={1} className="text-[1.25em]">
                {creating ? "Add section" : "Edit section"}
              </Heading>
              <Text variant="muted" className="mt-1">
                Name, position, and the categories shown in this home row.
              </Text>
            </div>
            <Button type="button" variant="ghost" size="sm" onClick={close}>
              Close
            </Button>
          </header>
          <div className="grid min-h-0 flex-1 content-start gap-5 overflow-auto overscroll-contain px-5 py-5">
            <div className="grid gap-4 sm:grid-cols-[minmax(0,1fr)_7.5rem]">
              <Field
                label="Name"
                htmlFor="section-name"
                hint="Shown as the section heading in the app"
              >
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
                    A category is a name plus any image links you want to show.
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
                  categories={categories}
                  taken={current.categories
                    .filter((item) => item.key !== category.key)
                    .map((item) => item.name)}
                  categoriesLoading={categoriesLoading}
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
              {!categoriesLoading && categories.length === 0 ? (
                <Text className="text-[13px] text-muted">
                  Add a category on a catalog product before creating a section.
                </Text>
              ) : null}
            </section>
          </div>
          <footer className="flex flex-wrap items-center justify-end gap-3 border-t border-line px-5 py-3">
            {message ? (
              <Text role="alert" className="mr-auto text-[12.5px] font-bold text-rose">
                {message}
              </Text>
            ) : null}
            <Stack direction="row" className="gap-2">
              <Button type="button" variant="ghost" onClick={close}>
                Cancel
              </Button>
              <Button type="submit" disabled={saving || categories.length === 0}>
                Save section
              </Button>
            </Stack>
          </footer>
        </form>
      </DialogClose.Provider>
    </dialog>
  );
}

function CategoryFields({
  index,
  category,
  categories,
  taken,
  categoriesLoading,
  removable,
  onChange,
  onRemove,
}: {
  index: number;
  category: DraftCategory;
  categories: string[];
  taken: string[];
  categoriesLoading: boolean;
  removable: boolean;
  onChange: (category: DraftCategory) => void;
  onRemove: () => void;
}) {
  const blocked = new Set(taken.filter(Boolean));
  const available = categories.filter((name) => !blocked.has(name));
  const choices =
    category.name && !available.includes(category.name) ? [category.name, ...available] : available;
  const selectId = `section-category-${category.key}`;
  const imagesId = `section-category-images-${category.key}`;

  return (
    <div className="grid gap-3 rounded-lg border border-line bg-paper p-3">
      <div className="flex items-start gap-3">
        <span
          aria-hidden
          className="mt-8 grid size-6 shrink-0 place-items-center rounded-full bg-wash text-[12px] font-bold text-mid"
        >
          {index + 1}
        </span>
        <Field
          className="min-w-0 flex-1"
          label="Category"
          htmlFor={selectId}
          hint="Categories already used on a drug or FMCG product"
        >
          <select
            id={selectId}
            name={selectId}
            data-slot="select"
            className={inputVariants()}
            required
            value={category.name}
            disabled={categoriesLoading || choices.length === 0}
            onChange={(event) => onChange({ ...category, name: event.target.value })}
          >
            <option value="">
              {categoriesLoading ? "Loading categories" : "Choose a category"}
            </option>
            {choices.map((name) => (
              <option key={name} value={name}>
                {name}
              </option>
            ))}
          </select>
        </Field>
        {removable ? (
          <Button type="button" size="sm" variant="ghost" className="mt-7" onClick={onRemove}>
            Remove
          </Button>
        ) : null}
      </div>
      <fieldset className="grid gap-2 border-0 p-0 pl-9">
        <legend className="text-[11.5px] font-bold tracking-wide text-ink-2">Image URLs</legend>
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
        <Text variant="caption">Optional. Paste a link for each image.</Text>
      </fieldset>
    </div>
  );
}
