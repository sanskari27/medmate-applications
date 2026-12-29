import type { Ref } from "react";
import { Text } from "@medmate/ui";
import { IconClip, IconClose, IconSend } from "@/components/atoms/Icon";
import { cn } from "@/libs/utils/className";
import { sizeLabel, TEXT_MAX, type Draft } from "../chatModel";
import { IconButton } from "./IconButton";

export function Composer({
  to,
  draft,
  busy,
  problem,
  inputRef,
  onText,
  onFile,
  onSend,
}: {
  to: string;
  draft: Draft;
  busy: boolean;
  problem: string | null;
  inputRef: Ref<HTMLTextAreaElement>;
  onText: (text: string) => void;
  onFile: (file: File | null) => void;
  onSend: () => void;
}) {
  const { text, file } = draft;
  const over = text.trim().length - TEXT_MAX;
  const ready = !busy && over <= 0 && (text.trim() !== "" || file !== null);
  return (
    <form
      className="shrink-0 border-t border-line bg-paper px-3 pt-3 pb-2 min-[900px]:px-5"
      onSubmit={(event) => {
        event.preventDefault();
        if (ready) onSend();
      }}
    >
      <div className="rounded-lg border border-[#7f978a] bg-paper transition-[border-color,box-shadow] duration-150 focus-within:border-mid focus-within:shadow-focus">
        {file ? (
          <div className="px-3 pt-3">
            <span className="inline-flex max-w-full items-center gap-2 rounded-sm bg-wash py-1 pr-1 pl-3 text-13">
              <span className="truncate font-semibold">{file.name}</span>
              <span className="shrink-0 text-muted tabular-nums">{sizeLabel(file.size)}</span>
              <IconButton label="Remove file" className="size-7" onClick={() => onFile(null)}>
                <IconClose size={15} />
              </IconButton>
            </span>
          </div>
        ) : null}
        <div className="flex items-end gap-1 p-1.5">
          <label
            title="Attach a file"
            className="grid size-9 shrink-0 cursor-pointer place-items-center rounded-md text-ink-2 transition-colors duration-150 hover:bg-wash hover:text-mid has-focus-visible:outline-2 has-focus-visible:outline-mid"
          >
            <IconClip size={19} />
            <input
              type="file"
              aria-label="Attach a file"
              className="sr-only"
              onChange={(event) => {
                const picked = event.target.files?.[0];
                if (picked) onFile(picked);
                // The same file can then be chosen again.
                event.target.value = "";
              }}
            />
          </label>
          <textarea
            ref={inputRef}
            rows={1}
            aria-label={`Message ${to}`}
            aria-describedby="chat-hint"
            aria-invalid={over > 0}
            placeholder={`Message ${to}`}
            value={text}
            onChange={(event) => onText(event.target.value)}
            onPaste={(event) => {
              const picture = event.clipboardData.files[0];
              // A table from Excel comes as text and as a picture. The text is wanted then.
              if (!picture || event.clipboardData.getData("text/plain")) return;
              event.preventDefault();
              onFile(picture);
            }}
            onKeyDown={(event) => {
              // Enter also chooses a word in the keyboards of many languages.
              if (event.key !== "Enter" || event.shiftKey || event.nativeEvent.isComposing) return;
              event.preventDefault();
              if (ready) onSend();
            }}
            className="field-sizing-content max-h-40 min-h-9 min-w-0 flex-1 resize-none border-0 bg-transparent px-1.5 py-2 text-sm leading-5 text-ink outline-none placeholder:text-faint max-[767px]:text-base"
          />
          <button
            type="submit"
            aria-label="Send"
            title="Send"
            disabled={!ready}
            className="grid size-9 shrink-0 cursor-pointer place-items-center rounded-md bg-mid text-white transition-colors duration-150 hover:bg-[#27694a] disabled:pointer-events-none disabled:bg-[#e9efeb] disabled:text-faint"
          >
            <IconSend size={18} />
          </button>
        </div>
      </div>
      <div className="flex items-center min-[900px]:min-h-6 justify-between gap-3 px-1 pt-1">
        {problem ? (
          <Text id="chat-hint" role="alert" className="text-xs font-semibold text-rose-ink">
            {problem}
          </Text>
        ) : (
          <Text id="chat-hint" className="text-xs text-muted max-[899px]:sr-only">
            Enter sends. Shift + Enter starts a new line.
          </Text>
        )}
        {over > -200 ? (
          <Text
            role="status"
            className={cn(
              "shrink-0 text-xs tabular-nums",
              over > 0 ? "font-semibold text-rose-ink" : "text-muted",
            )}
          >
            {over > 0 ? `${over} characters too long` : `${-over} characters left`}
          </Text>
        ) : null}
      </div>
    </form>
  );
}
