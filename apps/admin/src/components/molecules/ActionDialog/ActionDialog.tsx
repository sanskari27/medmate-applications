import { useId, useRef, useState, type ReactNode } from "react";
import { Button, Select, Text } from "@medmate/ui";
import type { ReasonCode } from "@/libs/types/approvals";
import { ModalDialog } from "../ModalDialog";
import { Notice } from "../Notice";

const OTHER = "other";
/** The server refuses a shorter explanation of "Other". */
const EXPLAINED = 10;

/**
 * Asks before an action. Keep it open until the server answers: close it after success, and pass
 * the message as `error` after a failure, so that the typed reason stays.
 * Only a press on its button confirms. Enter in a field does nothing, also from a barcode scanner.
 */
export function ActionDialog({
  title,
  children,
  confirm,
  tone = "plain",
  reason,
  secondPerson,
  preview,
  busy,
  error,
  onConfirm,
  onClose,
}: {
  /** The question, for example "Cancel this order?". */
  title: string;
  /** What will happen, in plain words, with the real amount and people. Also extra fields. */
  children: ReactNode;
  /** The button. It names the action, for example "Cancel order". */
  confirm: string;
  /** danger: it takes something away from a person, or cannot be undone. */
  tone?: "plain" | "danger";
  /**
   * Asks for a reason. Leave it out when the action needs none.
   * With `codes`, the person chooses one first, and must write the text only for "Other".
   */
  reason?: { label?: string; hint?: string; limit: number; codes?: ReasonCode[] };
  /** Who must approve after this person, for example "An admin must approve this request." */
  secondPerson?: string;
  /** What the reason leads to, under the reason field. */
  preview?: (reason: string, code: string) => ReactNode;
  busy: boolean;
  error: string | null;
  onConfirm: (reason: string, code?: string) => void;
  onClose: () => void;
}) {
  const id = useId();
  const field = useRef<HTMLTextAreaElement>(null);
  const list = useRef<HTMLSelectElement>(null);
  const [text, setText] = useState("");
  const [code, setCode] = useState("");
  const [missing, setMissing] = useState<"code" | "text" | null>(null);
  const label = reason?.label ?? "Reason";
  const codes = reason?.codes;

  function press() {
    if (busy) return;
    if (codes && !code) {
      setMissing("code");
      list.current!.focus();
      return;
    }
    const enough = codes ? (code === OTHER ? EXPLAINED : 0) : 1;
    if (reason && text.trim().length < enough) {
      setMissing("text");
      field.current!.focus();
      return;
    }
    if (codes) onConfirm(text.trim(), code);
    else onConfirm(text.trim());
  }

  return (
    <ModalDialog
      title={title}
      titleId={`${id}-title`}
      describedBy={`${id}-body`}
      locked={busy}
      onClose={onClose}
    >
      <div className="grid gap-4">
        <div id={`${id}-body`} className="grid gap-3 text-sm text-ink-2">
          {children}
        </div>
        {secondPerson ? <Notice tone="info">{secondPerson}</Notice> : null}
        {codes ? (
          <div className="grid gap-1.5">
            <label htmlFor={`${id}-code`} className="text-xs font-bold text-ink-2">
              Reason
            </label>
            <Select
              ref={list}
              id={`${id}-code`}
              value={code}
              aria-required
              aria-invalid={missing === "code"}
              aria-describedby={missing === "code" ? `${id}-choose` : undefined}
              onChange={(event) => {
                setCode(event.target.value);
                setMissing(null);
              }}
            >
              <option value="">Choose a reason</option>
              {codes.map((item) => (
                <option key={item.code} value={item.code}>
                  {item.label}
                </option>
              ))}
            </Select>
            {missing === "code" ? (
              <Text
                id={`${id}-choose`}
                role="alert"
                className="text-xs font-semibold text-rose-ink"
              >
                Choose a reason first.
              </Text>
            ) : null}
          </div>
        ) : null}
        {reason ? (
          <div className="grid gap-1.5">
            <label htmlFor={`${id}-reason`} className="text-xs font-bold text-ink-2">
              {label}
            </label>
            <textarea
              ref={field}
              id={`${id}-reason`}
              rows={3}
              maxLength={reason.limit}
              value={text}
              aria-required={!codes || code === OTHER}
              aria-invalid={missing === "text"}
              aria-describedby={`${id}-hint`}
              onChange={(event) => {
                setText(event.target.value);
                setMissing(null);
              }}
              className="w-full resize-y rounded-sm border border-line-2 bg-paper px-3 py-2 text-sm text-ink outline-none focus:border-mid focus:shadow-focus"
            />
            <Text
              id={`${id}-hint`}
              role={missing === "text" ? "alert" : undefined}
              className={
                missing === "text" ? "text-xs font-semibold text-rose-ink" : "text-xs text-muted"
              }
            >
              {missing === "text"
                ? codes
                  ? `Explain the reason with at least ${EXPLAINED} characters.`
                  : `Write the ${label.toLowerCase()} first.`
                : (reason.hint ?? `Up to ${reason.limit} characters.`)}
            </Text>
          </div>
        ) : null}
        {preview?.(text.trim(), code)}
        {error ? <Notice tone="bad">{error}</Notice> : null}
        <div className="flex flex-wrap justify-end gap-2.5">
          <Button
            type="button"
            variant="ghost"
            aria-disabled={busy}
            onClick={() => busy || onClose()}
          >
            Go back
          </Button>
          <Button
            type="button"
            onClick={press}
            aria-disabled={busy}
            aria-busy={busy}
            className={
              tone === "danger"
                ? "border-rose-ink bg-rose-ink text-white hover:bg-[#991b1b]"
                : undefined
            }
          >
            {confirm}
          </Button>
        </div>
      </div>
    </ModalDialog>
  );
}
