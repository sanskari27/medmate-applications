import { useState } from "react";
import { Button, type DataTableColumn, Switch, Text } from "@medmate/ui";
import { RowActions } from "@/components/molecules/RowActions";
import { StatusPill } from "@/components/molecules/StatusPill";
import { ListTable, Page } from "@/components/organisms";
import { useAction } from "@/libs/hooks/useAction";
import { useLoad } from "@/libs/hooks/useLoad";
import type { Faq } from "@/libs/utils/support/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { useCan } from "@/store/slices/auth";
import { createFaq, fetchFaqs, reorderFaqs, selectFaqs, updateFaq } from "@/store/slices/support";
import { FaqDialog } from "./components/FaqDialog";

export function FaqsPage() {
  const editor = useCan()("support:act");
  const dispatch = useAppDispatch();
  const faqs = useAppSelector(selectFaqs);
  const reload = useLoad(() => dispatch(fetchFaqs()));
  const items = faqs.data ?? [];
  const [open, setOpen] = useState<Faq | "new" | null>(null);
  const { busy, error, notice, run, clear } = useAction("Could not save this FAQ");

  function edit(faq: Faq | "new") {
    clear();
    setOpen(faq);
  }

  function move(row: Faq, direction: -1 | 1) {
    const ids = items.map((item) => item.id);
    const from = ids.indexOf(row.id);
    ids.splice(from, 1);
    ids.splice(from + direction, 0, row.id);
    void run(() => dispatch(reorderFaqs(ids)).unwrap());
  }

  async function save(faq: Faq | "new", question: string, answer: string) {
    const saved = await run(
      () =>
        faq === "new"
          ? dispatch(createFaq({ question, answer })).unwrap()
          : dispatch(
              updateFaq({ id: faq.id, question, answer, published: faq.published }),
            ).unwrap(),
      "The FAQ is saved.",
    );
    if (saved) setOpen(null);
  }

  const columns: DataTableColumn<Faq>[] = [
    {
      key: "question",
      header: "Question",
      render: (row) => (
        <>
          <Text className="font-semibold text-ink">{row.question}</Text>
          <Text className="mt-0.5 line-clamp-2 max-w-[80ch] text-[12.5px] text-muted">
            {row.answer}
          </Text>
        </>
      ),
    },
    {
      key: "published",
      header: "Shown in the app",
      cellClassName: "whitespace-nowrap",
      render: (row) =>
        editor ? (
          <Switch
            checked={row.published}
            label={row.published ? `Hide ${row.question}` : `Publish ${row.question}`}
            onClick={() =>
              void run(() => dispatch(updateFaq({ ...row, published: !row.published })).unwrap())
            }
          />
        ) : (
          <StatusPill
            tone={row.published ? "good" : "quiet"}
            label={row.published ? "Published" : "Hidden"}
          />
        ),
    },
  ];
  if (editor) {
    columns.push({
      key: "actions",
      header: <span className="sr-only">Actions</span>,
      align: "right",
      cellClassName: "whitespace-nowrap",
      render: (row) => (
        <RowActions>
          <Button
            variant="ghost"
            size="sm"
            aria-label={`Edit ${row.question}`}
            onClick={() => edit(row)}
          >
            Edit
          </Button>
          <Button
            variant="ghost"
            size="sm"
            aria-label={`Move up ${row.question}`}
            disabled={row.id === items[0]?.id}
            onClick={() => move(row, -1)}
          >
            Move up
          </Button>
          <Button
            variant="ghost"
            size="sm"
            aria-label={`Move down ${row.question}`}
            disabled={row.id === items.at(-1)?.id}
            onClick={() => move(row, 1)}
          >
            Move down
          </Button>
        </RowActions>
      ),
    });
  }

  return (
    <Page
      title="FAQs"
      sub="Questions and answers that pharmacies read in the app, in this order."
      notice={notice}
      error={open ? null : error}
      actions={editor ? <Button onClick={() => edit("new")}>Add FAQ</Button> : null}
    >
      <ListTable
        noun={["FAQ", "FAQs"]}
        state={faqs}
        rows={(data) => data}
        columns={columns}
        rowKey={(row) => row.id}
        failed="Could not load FAQs"
        empty={{ title: "No FAQs yet", body: "Add the first question that pharmacies often ask." }}
        onRefresh={reload}
      />
      {open ? (
        <FaqDialog
          faq={open === "new" ? null : open}
          busy={busy}
          error={error}
          onClose={() => setOpen(null)}
          onSave={(question, answer) => void save(open, question, answer)}
        />
      ) : null}
    </Page>
  );
}
