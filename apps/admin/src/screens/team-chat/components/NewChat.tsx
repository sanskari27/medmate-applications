import { useState } from "react";
import { Button, Field, Heading, Input, Text } from "@medmate/ui";
import { teamChatService, type TeamChatPerson, type TeamChatThread } from "@/services/team-chat";
import { IconChevronLeft } from "@/components/atoms/Icon";
import { Loaded } from "@/components/molecules/PageStates";
import type { useAction } from "@/libs/hooks/useAction";
import { cn } from "@/libs/utils/className";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchChatPeople, selectChatPeople } from "@/store/slices/team-chat";
import { listOf } from "../chatModel";
import { PersonAvatar } from "./ChatAvatar";
import { IconButton } from "./IconButton";

const row =
  "flex w-full cursor-pointer items-center gap-3 rounded-md px-2 py-2 text-left transition-colors duration-150 hover:bg-wash-2";

/** Takes the place of the chat list, so the open conversation stays in view. */
export function NewChat({
  me,
  busy,
  run,
  onCreated,
  onClose,
}: {
  me: string;
  busy: boolean;
  run: ReturnType<typeof useAction>["run"];
  onCreated: (thread: TeamChatThread) => Promise<void>;
  onClose: () => void;
}) {
  const dispatch = useAppDispatch();
  const people = useAppSelector(selectChatPeople);
  const [kind, setKind] = useState<"direct" | "group">("direct");
  const [find, setFind] = useState("");
  const [name, setName] = useState("");
  const [ids, setIds] = useState<string[]>([]);

  const create = (work: () => Promise<TeamChatThread>) =>
    void run(async () => onCreated(await work()));

  const face = (person: TeamChatPerson) => (
    <>
      <PersonAvatar id={person.id} name={person.displayName} />
      <span className="grid min-w-0 flex-1 grid-cols-[minmax(0,1fr)]">
        <span className="truncate text-sm font-semibold">{person.displayName}</span>{" "}
        <span className="truncate text-xs text-muted">{person.roleLabel}</span>
      </span>
    </>
  );

  return (
    <form
      className="flex min-h-0 flex-1 flex-col"
      onSubmit={(event) => {
        event.preventDefault();
        if (kind === "group" && name.trim()) create(() => teamChatService.group(name, ids));
      }}
    >
      <div className="grid gap-3 px-4 pt-4 pb-3">
        <div className="flex items-center gap-1">
          <IconButton label="Back to chats" className="-ml-2" onClick={onClose}>
            <IconChevronLeft size={18} />
          </IconButton>
          <Heading level={2} className="text-base font-bold">
            New chat
          </Heading>
        </div>
        <div role="group" aria-label="Kind of chat" className="flex rounded-sm bg-canvas p-1">
          {(["direct", "group"] as const).map((value) => (
            <button
              key={value}
              type="button"
              aria-pressed={kind === value}
              onClick={() => setKind(value)}
              className={cn(
                "flex-1 cursor-pointer rounded-xs py-1.5 text-13 font-semibold transition-colors duration-150",
                kind === value ? "bg-paper text-ink shadow-sm" : "text-muted hover:text-ink",
              )}
            >
              {value === "direct" ? "One person" : "Group"}
            </button>
          ))}
        </div>
        {kind === "group" ? (
          <Field label="Group name" htmlFor="chat-group" gap="tight">
            <Input
              id="chat-group"
              maxLength={80}
              autoComplete="off"
              value={name}
              onChange={(event) => setName(event.target.value)}
            />
          </Field>
        ) : null}
        <Input
          type="search"
          aria-label="Find a colleague"
          placeholder="Find a colleague"
          autoComplete="off"
          value={find}
          onChange={(event) => setFind(event.target.value)}
        />
      </div>
      <div className="relative min-h-0 flex-1 overflow-y-auto overscroll-contain px-2 pb-3">
        <Loaded
          state={people}
          loading="Loading colleagues"
          failed="Could not load Team Chat"
          onRetry={() => void dispatch(fetchChatPeople())}
        >
          {(data) => {
            const shown = listOf(data).filter(
              (person) =>
                person.id !== me &&
                person.displayName.toLowerCase().includes(find.trim().toLowerCase()),
            );
            if (!shown.length) {
              return (
                <Text className="px-2 py-3 text-13 text-muted">No colleague has this name.</Text>
              );
            }
            return (
              <ul
                aria-label="Colleagues"
                className="m-0 grid list-none grid-cols-[minmax(0,1fr)] gap-0.5 p-0"
              >
                {shown.map((person) => (
                  <li key={person.id}>
                    {kind === "direct" ? (
                      <button
                        type="button"
                        disabled={busy}
                        className={row}
                        onClick={() => create(() => teamChatService.direct(person.id))}
                      >
                        {face(person)}
                      </button>
                    ) : (
                      <label className={cn(row, ids.includes(person.id) && "bg-wash")}>
                        {face(person)}
                        <input
                          type="checkbox"
                          className="size-4"
                          checked={ids.includes(person.id)}
                          onChange={(event) =>
                            setIds(
                              event.target.checked
                                ? [...ids, person.id]
                                : ids.filter((id) => id !== person.id),
                            )
                          }
                        />
                      </label>
                    )}
                  </li>
                ))}
              </ul>
            );
          }}
        </Loaded>
      </div>
      {kind === "group" ? (
        <div className="border-t border-line p-3">
          <Button type="submit" block disabled={busy || !name.trim()}>
            {ids.length ? `Create group with ${ids.length}` : "Create group"}
          </Button>
        </div>
      ) : null}
    </form>
  );
}
