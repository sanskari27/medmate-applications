import { useState, type FormEvent } from "react";
import { useNavigate } from "react-router-dom";
import { Button, type DataTableColumn, Field, Input, Text } from "@medmate/ui";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { SearchField } from "@/components/molecules/Filters";
import { RecordLink } from "@/components/molecules/RecordLink";
import { RowActions } from "@/components/molecules/RowActions";
import { Section } from "@/components/molecules/Section";
import { ListTable, Page } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useListView } from "@/libs/hooks/useListView";
import { useLoad } from "@/libs/hooks/useLoad";
import { displayDateTime } from "@/libs/utils/dateUtils";
import type { PrepSummary } from "@/libs/utils/prep/model";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  createPrep,
  deletePrep,
  fetchPreps,
  renamePrep,
  selectPrepCreate,
  selectPrepDelete,
  selectPrepRename,
  selectPreps,
} from "@/store/slices/prep";

const NO_FILTERS = { q: "" };

function when(value: string) {
  const formatted = displayDateTime(value);
  return formatted === "—" ? value : formatted;
}

export function PrepListPage() {
  const navigate = useNavigate();
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectPreps);
  const creating = useAppSelector(selectPrepCreate).status === "loading";
  const renaming = useAppSelector(selectPrepRename).status === "loading";
  const deleting = useAppSelector(selectPrepDelete).status === "loading";
  const view = useListView(NO_FILTERS);
  const reload = useLoad(() => dispatch(fetchPreps()));
  const [name, setName] = useState("");
  const [editing, setEditing] = useState<string | null>(null);
  const [draft, setDraft] = useState("");
  const [pendingDelete, setPendingDelete] = useState<PrepSummary | null>(null);
  const { error, run, clear } = useAction("Could not save this list");
  const needle = view.filters.q.toLowerCase();
  const matching = (rows: PrepSummary[]) =>
    rows.filter((row) => row.name.toLowerCase().includes(needle));

  function create(event: FormEvent) {
    event.preventDefault();
    void run(async () => {
      const created = await dispatch(createPrep({ name })).unwrap();
      navigate(`/inventory-prep/${created.list.id}`);
    });
  }

  async function rename(id: string) {
    const done = await run(() => dispatch(renamePrep({ id, name: draft })).unwrap());
    if (done) setEditing(null);
  }

  async function remove(id: string) {
    const done = await run(() => dispatch(deletePrep(id)).unwrap());
    if (done) setPendingDelete(null);
  }

  const columns: DataTableColumn<PrepSummary>[] = [
    {
      key: "name",
      header: "Name",
      render: (row) =>
        editing === row.id ? (
          <form
            className="flex flex-wrap items-center gap-2"
            onSubmit={(event) => {
              event.preventDefault();
              void rename(row.id);
            }}
          >
            <label className="sr-only" htmlFor={`rename-${row.id}`}>
              Name
            </label>
            <Input
              id={`rename-${row.id}`}
              value={draft}
              maxLength={80}
              required
              onChange={(event) => setDraft(event.target.value)}
            />
            <Button type="submit" size="sm" variant="line" disabled={renaming}>
              Save name
            </Button>
          </form>
        ) : (
          <RecordLink to={`/inventory-prep/${row.id}`}>{row.name}</RecordLink>
        ),
    },
    {
      key: "rows",
      header: "Rows",
      align: "right",
      cellClassName: "tabular-nums",
      render: (row) => row.lineCount,
    },
    {
      key: "updated",
      header: "Updated",
      cellClassName: "whitespace-nowrap text-muted",
      render: (row) => when(row.updatedAt),
    },
    {
      key: "actions",
      header: <span className="sr-only">Actions</span>,
      align: "right",
      cellClassName: "whitespace-nowrap",
      render: (row) => (
        <RowActions
          danger={
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="text-rose-ink"
              aria-label={`Delete ${row.name}`}
              onClick={() => {
                clear();
                setPendingDelete(row);
              }}
            >
              Delete
            </Button>
          }
        >
          <Button
            type="button"
            variant="ghost"
            size="sm"
            aria-label={`Rename ${row.name}`}
            onClick={() => {
              setEditing(row.id);
              setDraft(row.name);
            }}
          >
            Rename
          </Button>
        </RowActions>
      ),
    },
  ];

  return (
    <Page
      title="Opening stock"
      sub="A list stays on this account until you export it and hand the file to the pharmacy."
      error={pendingDelete ? null : error}
    >
      <Section title="New list">
        <form className="flex flex-wrap items-end gap-3" onSubmit={create}>
          <Field label="Name" htmlFor="prep-name" className="min-w-[220px] flex-1">
            <Input
              id="prep-name"
              name="name"
              value={name}
              maxLength={80}
              required
              autoComplete="off"
              onChange={(event) => setName(event.target.value)}
            />
          </Field>
          <Button type="submit" disabled={creating}>
            Create
          </Button>
        </form>
      </Section>
      <ListTable
        noun={["list", "lists"]}
        state={list}
        rows={(data) => matching(data.lists)}
        view={view}
        columns={columns}
        rowKey={(row) => row.id}
        rowTo={(row) => `/inventory-prep/${row.id}`}
        failed="Could not load lists."
        empty={{ title: "No lists yet", body: "Give a list a name above to start it." }}
        onRefresh={reload}
        filters={
          <SearchField
            label="Search lists"
            hint="List name"
            value={view.filters.q}
            onSearch={(q) => view.set({ q })}
          />
        }
      />
      {pendingDelete ? (
        <ActionDialog
          title={`Delete ${pendingDelete.name}?`}
          confirm="Delete list"
          tone="danger"
          busy={deleting}
          error={error}
          onClose={() => {
            clear();
            setPendingDelete(null);
          }}
          onConfirm={() => void remove(pendingDelete.id)}
        >
          <Text>
            {pendingDelete.name} and its {pendingDelete.lineCount}{" "}
            {pendingDelete.lineCount === 1 ? "row" : "rows"} are removed. This cannot be undone.
          </Text>
        </ActionDialog>
      ) : null}
    </Page>
  );
}
