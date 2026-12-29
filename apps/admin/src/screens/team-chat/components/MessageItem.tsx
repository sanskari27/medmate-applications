import { useState } from "react";
import { Button, Text } from "@medmate/ui";
import type { TeamChatMessage } from "@/services/team-chat";
import {
  IconCheck,
  IconDoubleCheck,
  IconDownload,
  IconPencil,
  IconTrash,
} from "@/components/atoms/Icon";
import { formatWhen } from "@/libs/utils/orders/model";
import { cn } from "@/libs/utils/className";
import { clock, sizeLabel, TEXT_MAX } from "../chatModel";
import { PersonAvatar } from "./ChatAvatar";
import { IconButton } from "./IconButton";

export function MessageItem({
  message,
  mine,
  direct,
  first,
  found,
  busy,
  onEdit,
  onDelete,
  onDownload,
}: {
  message: TeamChatMessage;
  mine: boolean;
  direct: boolean;
  first: boolean;
  /** A search result opened this message. */
  found: boolean;
  busy: boolean;
  onEdit: (text: string) => Promise<boolean>;
  onDelete: () => void;
  onDownload: () => void;
}) {
  const [edited, setEdited] = useState<string | null>(null);
  const [readers, setReaders] = useState(false);
  const theirsInRoom = !mine && !direct;

  if (edited !== null) {
    const empty = !edited.trim() && !message.fileName;
    const save = () => {
      if (!busy && !empty) void onEdit(edited).then((saved) => saved && setEdited(null));
    };
    return (
      <form
        className="ml-auto grid w-full max-w-[560px] gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          save();
        }}
      >
        <textarea
          autoFocus
          aria-label="Edit message"
          maxLength={TEXT_MAX}
          value={edited}
          onChange={(event) => setEdited(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === "Escape") setEdited(null);
            if (event.key !== "Enter" || event.shiftKey || event.nativeEvent.isComposing) return;
            event.preventDefault();
            save();
          }}
          className="field-sizing-content max-h-60 min-h-[60px] w-full resize-none rounded-md border border-mid bg-paper px-3 py-2 text-sm text-ink outline-none focus:shadow-focus"
        />
        <div className="flex justify-end gap-2">
          <Button size="sm" variant="ghost" onClick={() => setEdited(null)}>
            Cancel
          </Button>
          <Button size="sm" type="submit" disabled={busy || empty}>
            Save
          </Button>
        </div>
      </form>
    );
  }

  return (
    <div className={cn("group flex items-end gap-2", mine && "justify-end")}>
      {theirsInRoom ? (
        <span className="w-8 shrink-0 self-start">
          {first ? <PersonAvatar id={message.authorId} name={message.authorName} /> : null}
        </span>
      ) : null}
      <div
        className={cn(
          "grid max-w-[min(82%,68ch)] min-w-0 gap-1",
          mine ? "justify-items-end" : "justify-items-start",
        )}
      >
        {theirsInRoom && first ? (
          <span className="text-13 font-semibold text-ink-2">{message.authorName}</span>
        ) : (
          <span className="sr-only">{mine ? "You" : message.authorName}</span>
        )}
        <div
          className={cn(
            "max-w-full rounded-lg px-3.5 py-2",
            found && "animate-[chat-flash_1.8s_ease-out]",
            message.deleted
              ? "border border-dashed border-line-2 text-muted"
              : mine
                ? "bg-dark text-white selection:bg-mint selection:text-deep"
                : "bg-paper text-ink shadow-sm",
            first && (mine ? "rounded-tr-xs" : "rounded-tl-xs"),
          )}
        >
          {message.fileName && !message.deleted ? (
            <button
              type="button"
              aria-label={`Download ${message.fileName}`}
              onClick={onDownload}
              className={cn(
                "my-1 flex w-full max-w-[320px] cursor-pointer items-center gap-3 rounded-md px-3 py-2.5 text-left transition-colors duration-150",
                mine ? "bg-white/10 hover:bg-white/20" : "bg-canvas hover:bg-wash",
              )}
            >
              <IconDownload size={18} />
              <span className="grid min-w-0">
                <span className="truncate text-13 font-semibold">{message.fileName}</span>
                <span className={cn("text-xs", mine ? "text-mint" : "text-muted")}>
                  {sizeLabel(Number(message.fileSize))}
                </span>
              </span>
            </button>
          ) : null}
          <div className="flex flex-wrap items-end justify-end gap-x-3">
            {message.deleted ? (
              <Text className="mr-auto text-sm text-muted">Message deleted</Text>
            ) : message.body ? (
              <p className="m-0 mr-auto min-w-0 text-sm leading-[1.55] break-words whitespace-pre-wrap">
                {message.body}
              </p>
            ) : null}
            <div
              className={cn(
                "flex items-center justify-end gap-1.5 text-[11px] tabular-nums",
                mine && !message.deleted ? "text-mint" : "text-muted",
              )}
            >
              {message.editedAt && !message.deleted ? <span>Edited</span> : null}
              <time dateTime={message.createdAt} title={formatWhen(message.createdAt)}>
                {clock(message.createdAt)}
              </time>
              {mine && !message.deleted ? (
                direct ? (
                  <span className="inline-flex items-center gap-1">
                    {message.seenCount ? <IconDoubleCheck size={14} /> : <IconCheck size={13} />}
                    {message.seenCount ? "Seen" : "Sent"}
                  </span>
                ) : (
                  <button
                    type="button"
                    aria-expanded={readers}
                    onClick={() => setReaders(!readers)}
                    className="cursor-pointer rounded-xs underline decoration-mint/50 underline-offset-2 hover:decoration-mint focus-visible:outline-mint"
                  >
                    {message.seenCount} read
                  </button>
                )
              ) : null}
            </div>
          </div>
        </div>
        {readers ? (
          <Text className="text-xs text-muted">
            {message.seenNames.length ? `Read by ${message.seenNames.join(", ")}` : "Nobody yet"}
          </Text>
        ) : null}
      </div>
      {mine && !message.deleted ? (
        <div className="order-first flex shrink-0 self-center transition-opacity duration-150 [@media(hover:hover)]:opacity-0 [@media(hover:hover)]:group-focus-within:opacity-100 [@media(hover:hover)]:group-hover:opacity-100">
          <IconButton label="Edit" className="size-8" onClick={() => setEdited(message.body)}>
            <IconPencil size={16} />
          </IconButton>
          <IconButton
            label="Delete"
            className="size-8 hover:bg-rose-bg hover:text-rose-ink"
            onClick={onDelete}
          >
            <IconTrash size={16} />
          </IconButton>
        </div>
      ) : null}
    </div>
  );
}
