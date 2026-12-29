import { useState } from "react";
import { Button, Field, Heading, Select } from "@medmate/ui";
import type { TeamChatPerson, TeamChatThread } from "@/services/team-chat";
import { IconClose } from "@/components/atoms/Icon";
import { useAppSelector } from "@/store";
import { selectChatPeople } from "@/store/slices/team-chat";
import { listOf } from "../chatModel";
import { PersonAvatar } from "./ChatAvatar";
import { IconButton } from "./IconButton";

export function PeoplePanel({
  thread,
  me,
  busy,
  onAdd,
  onRemove,
  onClose,
}: {
  thread: TeamChatThread;
  me: string;
  busy: boolean;
  onAdd: (accountId: string) => Promise<boolean>;
  onRemove: (person: TeamChatPerson) => void;
  onClose: () => void;
}) {
  const people = useAppSelector(selectChatPeople);
  const [adding, setAdding] = useState("");
  const group = thread.kind === "group";
  const outside = listOf(people.data).filter(
    (person) => !thread.members.some((member) => member.id === person.id),
  );
  return (
    <aside
      aria-label="People in this chat"
      className="absolute inset-y-0 right-0 z-20 flex w-full max-w-[300px] flex-col border-l border-line bg-paper shadow-pop min-[1360px]:static min-[1360px]:w-[270px] min-[1360px]:shadow-none"
    >
      <div className="flex h-[65px] shrink-0 items-center justify-between border-b border-line pr-3 pl-4">
        <Heading level={3} className="text-sm font-bold">
          People
        </Heading>
        <IconButton label="Close people" onClick={onClose}>
          <IconClose size={18} />
        </IconButton>
      </div>
      {group ? (
        <form
          className="border-b border-line p-4"
          onSubmit={(event) => {
            event.preventDefault();
            void onAdd(adding).then((added) => {
              if (added) setAdding("");
            });
          }}
        >
          <Field label="Add a person" htmlFor="chat-add" gap="tight">
            <div className="flex gap-2">
              <Select
                id="chat-add"
                value={adding}
                className="min-w-0 flex-1"
                onChange={(event) => setAdding(event.target.value)}
              >
                <option value="">Choose</option>
                {outside.map((person) => (
                  <option key={person.id} value={person.id}>
                    {person.displayName}
                  </option>
                ))}
              </Select>
              <Button type="submit" disabled={busy || !adding}>
                Add
              </Button>
            </div>
          </Field>
        </form>
      ) : null}
      <ul className="m-0 min-h-0 flex-1 list-none overflow-y-auto p-2">
        {thread.members.map((person) => (
          <li key={person.id} className="flex items-center gap-3 rounded-md px-2 py-2">
            <PersonAvatar id={person.id} name={person.displayName} />
            <span className="grid min-w-0 flex-1 grid-cols-[minmax(0,1fr)]">
              <span className="truncate text-sm font-semibold">{person.displayName}</span>
              <span className="truncate text-xs text-muted">
                {person.id === me ? "You, " : ""}
                {person.roleLabel}
              </span>
            </span>
            {group ? (
              <Button
                size="sm"
                variant="line"
                aria-label={person.id === me ? "Leave group" : `Remove ${person.displayName}`}
                disabled={busy}
                onClick={() => onRemove(person)}
              >
                {person.id === me ? "Leave" : "Remove"}
              </Button>
            ) : null}
          </li>
        ))}
      </ul>
    </aside>
  );
}
