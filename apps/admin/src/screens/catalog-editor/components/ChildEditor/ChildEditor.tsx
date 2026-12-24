import { Button, Text } from "@medmate/ui";
import { Section } from "@/components/molecules/Section";
import type { ChildList, Draft } from "@/libs/utils/catalog/model";
import { entryName } from "../../entryName";
import { CategoryBoard } from "../CategoryBoard/CategoryBoard";

export function ChildEditor({
  list,
  draft,
  onChange,
  onEdit,
}: {
  list: ChildList;
  draft: Draft;
  onChange: (draft: Draft) => void;
  onEdit: (index: number | null) => void;
}) {
  const textRows = list.shape === "text" ? (draft.texts[list.key] ?? []) : [];
  const objectRows = list.shape === "object" ? (draft.objects[list.key] ?? []) : [];
  const count = list.shape === "text" ? textRows.length : objectRows.length;
  const titles =
    list.shape === "text"
      ? textRows.map((value) => value.trim() || "Empty")
      : objectRows.map((row) => objectTitle(list, row));

  function remove(index: number) {
    if (list.shape === "text") {
      onChange({
        ...draft,
        texts: { ...draft.texts, [list.key]: textRows.filter((_, row) => row !== index) },
      });
      return;
    }
    onChange({
      ...draft,
      objects: {
        ...draft.objects,
        [list.key]: objectRows.filter((_, row) => row !== index),
      },
    });
  }

  if (list.key === "categories" && list.shape === "text") {
    return (
      <CategoryBoard
        names={textRows}
        onChange={(names) => onChange({ ...draft, texts: { ...draft.texts, [list.key]: names } })}
      />
    );
  }

  return (
    <Section
      title={list.label}
      flush
      action={
        <span className="flex items-center gap-3">
          <span className="text-[12.5px] tabular-nums text-muted">{count}</span>
          <Button
            type="button"
            size="sm"
            variant="line"
            aria-label={`Add ${entryName(list.label)}`}
            onClick={() => onEdit(null)}
          >
            Add
          </Button>
        </span>
      }
    >
      {count === 0 ? (
        <Text className="px-4 py-6 text-center text-[13.5px] text-muted">
          {`No ${list.label.toLowerCase()} yet.`}
        </Text>
      ) : (
        <ul className="max-h-80 divide-y divide-line overflow-y-auto">
          {titles.map((title, index) => {
            const meta =
              list.shape === "object" ? objectMeta(list, objectRows[index] ?? {}, title) : "";
            const editName = actionName("Edit", title, index, titles);
            const removeName = actionName("Remove", title, index, titles);
            return (
              <li key={`${list.key}-${index}`} className="flex items-center gap-3 px-4 py-2.5">
                <span className="min-w-0 flex-1">
                  <Text className="truncate text-[14px] font-bold text-dark">{title}</Text>
                  {meta ? (
                    <Text variant="muted" className="truncate">
                      {meta}
                    </Text>
                  ) : null}
                </span>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  className="shrink-0"
                  aria-label={editName}
                  onClick={() => onEdit(index)}
                >
                  Edit
                </Button>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  className="shrink-0"
                  aria-label={removeName}
                  onClick={() => remove(index)}
                >
                  Remove
                </Button>
              </li>
            );
          })}
        </ul>
      )}
    </Section>
  );
}

function objectTitle(list: Extract<ChildList, { shape: "object" }>, row: Record<string, string>) {
  const required = list.columns.find((column) => column.required);
  const primary = required ? (row[required.key] ?? "").trim() : "";
  if (primary) return primary;
  for (const column of list.columns) {
    const value = (row[column.key] ?? "").trim();
    if (value) return value;
  }
  return "Empty";
}

function objectMeta(
  list: Extract<ChildList, { shape: "object" }>,
  row: Record<string, string>,
  title: string,
) {
  return list.columns
    .map((column) => (row[column.key] ?? "").trim())
    .filter((value) => value && value !== title)
    .join(" · ");
}

function actionName(action: string, title: string, index: number, titles: string[]) {
  const duplicated = titles.filter((item) => item === title).length > 1;
  return duplicated ? `${action} ${title} ${index + 1}` : `${action} ${title}`;
}
