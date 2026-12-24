import { useState } from "react";
import { Button, Field, Input } from "@medmate/ui";
import { ModalDialog } from "@/components/molecules/ModalDialog";
import { Notice } from "@/components/molecules/Notice";
import type { Faq } from "@/libs/utils/support/model";

export function FaqDialog({
  faq,
  busy,
  error,
  onClose,
  onSave,
}: {
  /** null: a new one. */
  faq: Faq | null;
  busy: boolean;
  error: string | null;
  onClose: () => void;
  onSave: (question: string, answer: string) => void;
}) {
  const [question, setQuestion] = useState(faq?.question ?? "");
  const [answer, setAnswer] = useState(faq?.answer ?? "");

  return (
    <ModalDialog
      title={faq ? "Edit FAQ" : "Add FAQ"}
      titleId="faq-title"
      locked={busy}
      onClose={onClose}
    >
      <form
        className="grid gap-4"
        onSubmit={(event) => {
          event.preventDefault();
          onSave(question.trim(), answer.trim());
        }}
      >
        <Field label="Question" htmlFor="faq-question">
          <Input
            id="faq-question"
            value={question}
            onChange={(event) => setQuestion(event.target.value)}
          />
        </Field>
        <Field label="Answer" htmlFor="faq-answer">
          <textarea
            id="faq-answer"
            rows={5}
            value={answer}
            onChange={(event) => setAnswer(event.target.value)}
            className="w-full resize-y rounded-sm border border-line-2 bg-paper px-3 py-2 text-sm text-ink outline-none focus:border-mid focus:shadow-focus"
          />
        </Field>
        {error ? <Notice tone="bad">{error}</Notice> : null}
        <div className="flex justify-end gap-2.5">
          <Button variant="ghost" type="button" disabled={busy} onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" disabled={busy || !question.trim() || !answer.trim()}>
            Save
          </Button>
        </div>
      </form>
    </ModalDialog>
  );
}
