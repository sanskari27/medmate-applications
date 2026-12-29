import { useEffect, useState } from "react";
import { Heading, Input, Text } from "@medmate/ui";
import type { TeamChatThread } from "@/services/team-chat";
import { IconPlus, IconSearch } from "@/components/atoms/Icon";
import { Loaded } from "@/components/molecules/PageStates";
import { cn } from "@/libs/utils/className";
import { useAppDispatch, useAppSelector } from "@/store";
import {
  clearChatHits,
  fetchChatSearch,
  fetchChatThreads,
  selectChatHits,
  selectChatThreads,
} from "@/store/slices/team-chat";
import { aroundMatch, listOf, listTime, type Draft } from "../chatModel";
import { ThreadAvatar } from "./ChatAvatar";
import { IconButton } from "./IconButton";

const SEARCH_DELAY = 300;

export function ChatList({
  me,
  openId,
  drafts,
  onOpen,
  onNew,
}: {
  me: string;
  openId: string;
  drafts: Record<string, Draft>;
  onOpen: (threadId: string, messageId?: string) => void;
  onNew: () => void;
}) {
  const dispatch = useAppDispatch();
  const threads = useAppSelector(selectChatThreads);
  const hits = useAppSelector(selectChatHits);
  const [text, setText] = useState("");
  const query = text.trim();

  useEffect(() => {
    if (!query) {
      dispatch(clearChatHits());
      return;
    }
    const timer = window.setTimeout(() => void dispatch(fetchChatSearch(query)), SEARCH_DELAY);
    return () => window.clearTimeout(timer);
  }, [query, dispatch]);

  const named = (thread: TeamChatThread) => thread.name.toLowerCase().includes(query.toLowerCase());

  return (
    <>
      <div className="grid gap-3 px-4 pt-4 pb-3">
        <div className="flex items-center justify-between">
          <Heading level={2} className="text-base font-bold">
            Chats
          </Heading>
          <IconButton label="New chat" className="bg-wash text-mid" onClick={onNew}>
            <IconPlus size={18} />
          </IconButton>
        </div>
        <form
          role="search"
          className="relative"
          onSubmit={(event) => {
            event.preventDefault();
            if (query) void dispatch(fetchChatSearch(query));
            else void dispatch(fetchChatThreads());
          }}
        >
          <span className="pointer-events-none absolute inset-y-0 left-3 grid place-items-center text-muted">
            <IconSearch size={16} />
          </span>
          <Input
            type="search"
            aria-label="Search chats and messages"
            placeholder="Search chats and messages"
            maxLength={80}
            autoComplete="off"
            value={text}
            onChange={(event) => setText(event.target.value)}
            className="pl-9"
          />
        </form>
      </div>
      <div className="relative min-h-0 flex-1 overflow-y-auto overscroll-contain px-2 pb-3">
        <Loaded
          state={threads}
          loading="Loading chats"
          failed="Could not load Team Chat"
          onRetry={() => void dispatch(fetchChatThreads())}
        >
          {(data) => (
            <ul
              aria-label="Chats"
              className="m-0 grid list-none grid-cols-[minmax(0,1fr)] gap-0.5 p-0"
            >
              {listOf(data)
                .filter(named)
                .map((thread) => (
                  <li key={thread.id}>
                    <ThreadRow
                      thread={thread}
                      me={me}
                      open={thread.id === openId}
                      draft={thread.id === openId ? "" : (drafts[thread.id]?.text.trim() ?? "")}
                      onOpen={() => {
                        setText("");
                        onOpen(thread.id);
                      }}
                    />
                  </li>
                ))}
            </ul>
          )}
        </Loaded>
        {query ? (
          <section aria-label="Messages" className="pt-3">
            <Heading level={3} className="px-2 pb-1 text-13 font-bold text-ink-2">
              Messages
            </Heading>
            <Loaded
              state={hits}
              arg={query}
              keep
              loading="Searching messages"
              failed="Could not search Team Chat"
              onRetry={() => void dispatch(fetchChatSearch(query))}
            >
              {(data) =>
                data.length ? (
                  <ul className="m-0 grid list-none grid-cols-[minmax(0,1fr)] gap-0.5 p-0">
                    {data.map((hit) => {
                      const [before, match, after] = aroundMatch(hit.snippet, query);
                      return (
                        <li key={hit.messageId}>
                          <button
                            type="button"
                            className="grid w-full cursor-pointer grid-cols-[minmax(0,1fr)] gap-0.5 rounded-md px-2 py-2 text-left transition-colors duration-150 hover:bg-wash-2"
                            onClick={() => onOpen(hit.threadId, hit.messageId)}
                          >
                            <span className="flex items-baseline justify-between gap-2">
                              <span className="truncate text-13 font-semibold">{hit.sender}</span>{" "}
                              <span className="shrink-0 text-xs text-muted tabular-nums">
                                {listTime(hit.createdAt)}
                              </span>
                            </span>{" "}
                            <span className="line-clamp-2 text-13 break-words text-muted">
                              {before}
                              <mark className="rounded-[3px] bg-lgold text-ink">{match}</mark>
                              {after}
                            </span>
                          </button>
                        </li>
                      );
                    })}
                  </ul>
                ) : (
                  <Text className="px-2 py-1 text-13 text-muted">No message has these words.</Text>
                )
              }
            </Loaded>
          </section>
        ) : null}
      </div>
    </>
  );
}

function ThreadRow({
  thread,
  me,
  open,
  draft,
  onOpen,
}: {
  thread: TeamChatThread;
  me: string;
  open: boolean;
  draft: string;
  onOpen: () => void;
}) {
  return (
    <button
      type="button"
      aria-current={open ? "true" : undefined}
      onClick={onOpen}
      className={cn(
        "flex w-full cursor-pointer items-center gap-3 rounded-md px-2 py-2.5 text-left transition-colors duration-150",
        open ? "bg-wash" : "hover:bg-wash-2",
      )}
    >
      <ThreadAvatar thread={thread} me={me} />
      <span className="grid min-w-0 flex-1 grid-cols-[minmax(0,1fr)] gap-0.5">
        <span className="flex items-baseline justify-between gap-2">
          <span className={cn("truncate text-sm", thread.unread ? "font-bold" : "font-semibold")}>
            {thread.name}
          </span>{" "}
          <span className="shrink-0 text-xs text-muted tabular-nums">
            {listTime(thread.lastMessageAt)}
          </span>
        </span>{" "}
        <span className="flex items-center justify-between gap-2">
          <span
            className={cn(
              "truncate text-13",
              thread.unread ? "font-medium text-ink" : "text-muted",
            )}
          >
            {draft ? <span className="font-semibold text-amber-ink">Draft: </span> : null}
            {draft || thread.preview || "No messages yet"}
          </span>
          {thread.unread ? (
            <span className="grid h-5 min-w-5 shrink-0 place-items-center rounded-full bg-mid px-1.5 text-[11px] font-bold text-white tabular-nums">
              <span>
                {thread.unread}
                <span className="sr-only"> unread</span>
              </span>
            </span>
          ) : null}
        </span>
      </span>
    </button>
  );
}
