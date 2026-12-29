import { useLayoutEffect, useRef, useState, type Ref } from "react";
import { Button, Heading, Text } from "@medmate/ui";
import { teamChatService, type TeamChatMessage, type TeamChatThread } from "@/services/team-chat";
import { IconArrowDown, IconChevronLeft, IconClip, IconUsers } from "@/components/atoms/Icon";
import { EmptyState } from "@/components/molecules/EmptyState";
import { Loaded } from "@/components/molecules/PageStates";
import { useAction } from "@/libs/hooks/useAction";
import { argKey } from "@/libs/types/asyncState";
import { cn } from "@/libs/utils/className";
import { useAppSelector } from "@/store";
import { selectChatMessages } from "@/store/slices/team-chat";
import { chatRows, fileProblem, listOf, NO_DRAFT, otherPerson, type Draft } from "../chatModel";
import { ThreadAvatar } from "./ChatAvatar";
import { Composer } from "./Composer";
import { IconButton } from "./IconButton";
import { MessageItem } from "./MessageItem";

/** Closer to the end than this, the newest message stays in view. */
const NEAR_END = 80;

/** Give it the thread id as `key`: what it remembers belongs to one conversation. */
export function Conversation({
  thread,
  me,
  draft,
  busy,
  target,
  peopleOpen,
  inputRef,
  headRef,
  onBack,
  onPeople,
  onDraft,
  onArrived,
  onReload,
  onEdit,
  onDelete,
  onDownload,
}: {
  thread: TeamChatThread;
  me: string;
  draft: Draft;
  busy: boolean;
  /** The message that a search result opens. */
  target: string;
  peopleOpen: boolean;
  inputRef: Ref<HTMLTextAreaElement>;
  headRef: Ref<HTMLDivElement>;
  onBack: () => void;
  onPeople: () => void;
  onDraft: (change: (now: Draft) => Draft) => void;
  onArrived: () => void;
  onReload: () => void;
  onEdit: (message: TeamChatMessage, text: string) => Promise<boolean>;
  onDelete: (message: TeamChatMessage) => void;
  onDownload: (message: TeamChatMessage) => void;
}) {
  const messages = useAppSelector(selectChatMessages);
  const sending = useAction("Could not send this message");
  const box = useRef<HTMLDivElement>(null);
  const atEnd = useRef(true);
  const last = useRef("");
  const opened = useRef(false);
  const [openedAt] = useState(() => Date.now());
  const [unread] = useState(thread.unread);
  const [newFrom, setNewFrom] = useState("");
  const [found, setFound] = useState("");
  const [away, setAway] = useState(false);
  const [missed, setMissed] = useState(false);
  const [dragging, setDragging] = useState(false);
  const [wrongFile, setWrongFile] = useState<string | null>(null);
  const direct = thread.kind === "direct";
  const rows = messages.key === argKey(thread.id) ? listOf(messages.data) : null;
  const fresh = Number(messages.loadedAt) >= openedAt;

  function toEnd() {
    box.current!.scrollTop = box.current!.scrollHeight;
  }

  /** Not `scrollIntoView`: that also moves the frame and the page around the messages. */
  function toMessage(id: string) {
    const item = document.getElementById(`chat-message-${id}`);
    if (!item) return;
    // A little of what came before stays in view.
    box.current!.scrollTop = item.offsetTop - box.current!.clientHeight / 5;
  }

  useLayoutEffect(() => {
    if (!rows) return;
    const newest = rows.at(-1);
    const added = newest !== undefined && newest.id !== last.current;
    last.current = newest?.id ?? "";
    if (fresh && !opened.current) {
      opened.current = true;
      const theirs = rows.filter((row) => row.authorId !== me);
      if (unread) setNewFrom(theirs.at(-unread)?.id ?? "");
    }
    if (fresh && target) {
      setFound(target);
      onArrived();
      toMessage(target);
    } else if (atEnd.current || (added && newest.authorId === me)) toEnd();
    else if (added) setMissed(true);
    // `onArrived` is new on each render, and only new rows or a new target may move the list.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [rows, fresh, target]);

  useLayoutEffect(() => {
    // The line above the first new message is drawn now, so its height counts.
    if (newFrom && !found) toMessage(newFrom);
    // Only once: a search result that is opened later moves the list by itself.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [newFrom]);

  function attach(file: File | null) {
    const wrong = file && fileProblem(file);
    setWrongFile(wrong);
    if (!wrong) onDraft((now) => ({ ...now, file }));
  }

  async function send() {
    const sent = draft;
    setWrongFile(null);
    onDraft(() => NO_DRAFT);
    const ok = await sending.run(() => teamChatService.send(thread.id, sent.text, sent.file));
    if (ok) onReload();
    // What was typed in the meantime stays, after the text that was not sent.
    else {
      onDraft((now) => ({
        text: [sent.text, now.text].filter(Boolean).join("\n"),
        file: sent.file ?? now.file,
      }));
    }
  }

  return (
    <section
      aria-label={`Chat: ${thread.name}`}
      className="relative flex min-h-0 min-w-0 flex-1 flex-col"
      onDragOver={(event) => {
        if (!event.dataTransfer.types.includes("Files")) return;
        event.preventDefault();
        setDragging(true);
      }}
      onDragLeave={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setDragging(false);
      }}
      onDrop={(event) => {
        const file = event.dataTransfer.files[0];
        if (!file) return;
        event.preventDefault();
        setDragging(false);
        attach(file);
      }}
    >
      <div
        ref={headRef}
        tabIndex={-1}
        className="flex h-[65px] shrink-0 items-center gap-3 border-b border-line bg-paper px-3 outline-none min-[900px]:px-5"
      >
        <IconButton label="All chats" className="-mr-2 min-[900px]:hidden" onClick={onBack}>
          <IconChevronLeft size={20} />
        </IconButton>
        <ThreadAvatar thread={thread} me={me} />
        <div className="min-w-0 flex-1">
          <Heading level={2} className="truncate text-[15px] font-bold">
            {thread.name}
          </Heading>
          <Text className="truncate text-xs text-muted">
            {direct
              ? otherPerson(thread, me)?.roleLabel
              : thread.kind === "team"
                ? "Everyone at MedMate"
                : "Private group"}
          </Text>
        </div>
        {direct ? null : (
          <Button
            size="sm"
            variant="ghost"
            aria-expanded={peopleOpen}
            aria-label={`People, ${thread.members.length}`}
            onClick={onPeople}
          >
            <IconUsers size={16} />
            <span className="tabular-nums">{thread.members.length}</span>
          </Button>
        )}
      </div>
      <div className="relative min-h-0 flex-1 bg-canvas">
        <div
          ref={box}
          role="log"
          aria-label="Messages"
          tabIndex={0}
          className="relative h-full overflow-y-auto overscroll-contain px-3 pb-4 focus-visible:-outline-offset-2 min-[900px]:px-5"
          onScroll={(event) => {
            const { scrollHeight, scrollTop, clientHeight } = event.currentTarget;
            atEnd.current = scrollHeight - scrollTop - clientHeight < NEAR_END;
            setAway(!atEnd.current);
            if (atEnd.current) setMissed(false);
          }}
        >
          <Loaded
            state={messages}
            arg={thread.id}
            loading="Loading messages"
            failed="Could not load this chat"
            onRetry={onReload}
          >
            {(data) => {
              const list = chatRows(listOf(data));
              if (!list.length) {
                return (
                  <EmptyState
                    title="No messages yet"
                    body="Write the first one below. You can also drop a file here."
                  />
                );
              }
              return (
                <ol className="m-0 grid list-none grid-cols-[minmax(0,1fr)] p-0">
                  {list.map(({ message, day, first }) => (
                    <li
                      key={message.id}
                      id={`chat-message-${message.id}`}
                      className={first ? "pt-4" : "pt-1"}
                    >
                      {day ? (
                        <div className="pb-3 text-center text-xs font-semibold text-muted">
                          {day}
                        </div>
                      ) : null}
                      {newFrom === message.id ? (
                        <div className="flex items-center gap-3 pb-3 text-xs font-bold text-mid before:h-px before:flex-1 before:bg-soft after:h-px after:flex-1 after:bg-soft">
                          New messages
                        </div>
                      ) : null}
                      <MessageItem
                        message={message}
                        mine={message.authorId === me}
                        direct={direct}
                        first={first || newFrom === message.id}
                        found={found === message.id}
                        busy={busy}
                        onEdit={(text) => onEdit(message, text)}
                        onDelete={() => onDelete(message)}
                        onDownload={() => onDownload(message)}
                      />
                    </li>
                  ))}
                </ol>
              );
            }}
          </Loaded>
        </div>
        {away ? (
          <button
            type="button"
            onClick={toEnd}
            className={cn(
              "absolute bottom-3 left-1/2 inline-flex -translate-x-1/2 cursor-pointer items-center gap-1.5 rounded-full px-3.5 py-2 text-xs font-bold shadow-pop transition-colors duration-150",
              missed
                ? "bg-mid text-white hover:bg-[#27694a]"
                : "bg-paper text-ink-2 hover:bg-wash hover:text-mid",
            )}
          >
            <IconArrowDown size={14} />
            {missed ? "New messages" : "Latest"}
          </button>
        ) : null}
      </div>
      <Composer
        to={thread.name}
        draft={draft}
        busy={sending.busy}
        problem={wrongFile ?? sending.error}
        inputRef={inputRef}
        onText={(text) => onDraft((now) => ({ ...now, text }))}
        onFile={attach}
        onSend={() => void send()}
      />
      {dragging ? (
        <div className="pointer-events-none absolute inset-2 z-30 grid place-items-center rounded-md border-2 border-dashed border-mid bg-wash/95">
          <span className="grid justify-items-center gap-2 text-sm font-bold text-mid">
            <IconClip size={26} />
            Drop the file to attach it
          </span>
        </div>
      ) : null}
    </section>
  );
}
