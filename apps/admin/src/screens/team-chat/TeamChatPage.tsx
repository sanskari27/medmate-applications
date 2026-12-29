import { useEffect, useRef, useState } from "react";
import { Page } from "@/components/organisms";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { useAction } from "@/libs/hooks/useAction";
import { useLoad } from "@/libs/hooks/useLoad";
import { cn } from "@/libs/utils/className";
import { teamChatService, type TeamChatPerson, type TeamChatThread } from "@/services/team-chat";
import { useAppDispatch, useAppSelector } from "@/store";
import { useAuthState } from "@/store/slices/auth";
import {
  fetchChatMessages,
  fetchChatPeople,
  fetchChatThreads,
  selectChatThreads,
  selectChatTick,
} from "@/store/slices/team-chat";
import { listOf, NO_DRAFT, SPLIT, type Draft } from "./chatModel";
import { ChatList } from "./components/ChatList";
import { Conversation } from "./components/Conversation";
import { NewChat } from "./components/NewChat";
import { PeoplePanel } from "./components/PeoplePanel";

type Question = { title: string; body: string; confirm: string; work: () => Promise<unknown> };

function download(name: string, blob: Blob) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = name;
  link.click();
  URL.revokeObjectURL(url);
}

export function TeamChatPage() {
  const dispatch = useAppDispatch();
  const me = useAuthState().session?.account.id ?? "";
  const threads = useAppSelector(selectChatThreads);
  const tick = useAppSelector(selectChatTick);
  const [threadId, setThreadId] = useState("");
  const [target, setTarget] = useState("");
  const [drafts, setDrafts] = useState<Record<string, Draft>>({});
  const [creating, setCreating] = useState(false);
  const [peopleOpen, setPeopleOpen] = useState(false);
  /** Only on a narrow screen, which shows the chats or the conversation. */
  const [listOpen, setListOpen] = useState(false);
  const [question, setQuestion] = useState<Question | null>(null);
  const { busy, error, run, clear } = useAction("Could not update Team Chat");
  const input = useRef<HTMLTextAreaElement>(null);
  const head = useRef<HTMLDivElement>(null);

  const rows = listOf(threads.data);
  const thread = rows.find((item) => item.id === threadId) ?? rows[0];
  const openId = thread?.id ?? "";
  const shown = useRef(openId);
  shown.current = openId;

  useLoad(() => {
    void dispatch(fetchChatThreads());
    void dispatch(fetchChatPeople());
  }, tick);

  async function loadMessages(id: string) {
    // An answer about a chat that was left would take the place of the open one.
    if (shown.current !== id) return;
    const answer = await dispatch(fetchChatMessages(id));
    if (fetchChatMessages.fulfilled.match(answer) && shown.current === id) {
      // A failure only leaves the unread mark. The next message tries again.
      await teamChatService.read(id).catch(() => undefined);
    }
  }

  useLoad(() => {
    if (openId && !listOpen) void loadMessages(openId);
  }, `${openId}:${tick}:${listOpen}`);

  const [moved, setMoved] = useState(0);
  useEffect(() => {
    if (!moved) return;
    // On a phone the field would open the keyboard over the messages.
    if (window.innerWidth >= SPLIT) input.current?.focus();
    else head.current?.focus();
  }, [moved]);

  function open(id: string, messageId = "") {
    setThreadId(id);
    setTarget(messageId);
    setListOpen(false);
    setCreating(false);
    setMoved((count) => count + 1);
  }

  async function reload(id: string) {
    await Promise.all([loadMessages(id), dispatch(fetchChatThreads())]);
  }

  function ask(next: Question) {
    clear();
    setQuestion(next);
  }

  function askRemove(group: TeamChatThread, person: TeamChatPerson) {
    const leave = person.id === me;
    ask({
      title: leave ? `Leave ${group.name}?` : `Remove ${person.displayName}?`,
      body: leave
        ? "You will no longer see this group. Someone in the group can add you again."
        : `${person.displayName} will no longer see ${group.name}. You can add this person again.`,
      confirm: leave ? "Leave group" : "Remove person",
      work: async () => {
        await teamChatService.removeMember(group.id, person.id);
        await dispatch(fetchChatThreads());
      },
    });
  }

  const showList = listOpen || creating || !thread;
  return (
    <Page title="Team Chat" error={question ? null : error}>
      <div className="relative flex h-[calc(100dvh-144px)] min-h-[440px] overflow-clip rounded-lg border border-line bg-paper shadow-card min-[1100px]:h-[calc(100dvh-100px)]">
        <div
          className={cn(
            "min-h-0 w-full flex-col border-line min-[900px]:flex min-[900px]:w-[300px] min-[900px]:shrink-0 min-[900px]:border-r min-[1360px]:w-[330px]",
            showList ? "flex" : "hidden",
          )}
        >
          {creating ? (
            <NewChat
              me={me}
              busy={busy}
              run={run}
              onClose={() => setCreating(false)}
              onCreated={async (created) => {
                await dispatch(fetchChatThreads());
                open(created.id);
              }}
            />
          ) : (
            <ChatList
              me={me}
              openId={openId}
              drafts={drafts}
              onOpen={open}
              onNew={() => setCreating(true)}
            />
          )}
        </div>
        <div
          className={cn("min-w-0 flex-1 bg-canvas min-[900px]:flex", showList ? "hidden" : "flex")}
        >
          {thread ? (
            <Conversation
              key={thread.id}
              thread={thread}
              me={me}
              draft={drafts[thread.id] ?? NO_DRAFT}
              busy={busy}
              target={target}
              peopleOpen={peopleOpen}
              inputRef={input}
              headRef={head}
              onBack={() => setListOpen(true)}
              onPeople={() => setPeopleOpen(!peopleOpen)}
              onDraft={(change) =>
                setDrafts((all) => ({ ...all, [thread.id]: change(all[thread.id] ?? NO_DRAFT) }))
              }
              onArrived={() => setTarget("")}
              onReload={() => void reload(thread.id)}
              onEdit={(message, text) =>
                run(async () => {
                  await teamChatService.edit(message.id, text);
                  await reload(thread.id);
                })
              }
              onDelete={(message) =>
                ask({
                  title: "Delete this message?",
                  body: "Everyone in this chat will see “Message deleted” in its place. You cannot undo this.",
                  confirm: "Delete message",
                  work: async () => {
                    await teamChatService.remove(message.id);
                    await reload(thread.id);
                  },
                })
              }
              onDownload={(message) =>
                void run(async () => {
                  download(message.fileName!, await teamChatService.file(message.id));
                })
              }
            />
          ) : null}
          {thread && thread.kind !== "direct" && peopleOpen ? (
            <PeoplePanel
              key={`people-${thread.id}`}
              thread={thread}
              me={me}
              busy={busy}
              onClose={() => setPeopleOpen(false)}
              onAdd={(accountId) =>
                run(async () => {
                  await teamChatService.addMember(thread.id, accountId);
                  await dispatch(fetchChatThreads());
                })
              }
              onRemove={(person) => askRemove(thread, person)}
            />
          ) : null}
        </div>
      </div>
      {question ? (
        <ActionDialog
          title={question.title}
          confirm={question.confirm}
          tone="danger"
          busy={busy}
          error={error}
          onClose={() => {
            clear();
            setQuestion(null);
          }}
          onConfirm={() =>
            void run(question.work).then((done) => {
              if (done) setQuestion(null);
            })
          }
        >
          {question.body}
        </ActionDialog>
      ) : null}
    </Page>
  );
}
