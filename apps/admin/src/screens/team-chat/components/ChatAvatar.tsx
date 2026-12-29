import type { TeamChatThread } from "@/services/team-chat";
import { IconUsers } from "@/components/atoms/Icon";
import { cn } from "@/libs/utils/className";
import { initials, otherPerson, tint } from "../chatModel";

const box = "grid shrink-0 place-items-center font-bold select-none";
const sizes = { sm: "size-8 text-[11px]", md: "size-10 text-13" } as const;

export function PersonAvatar({
  id,
  name,
  size = "sm",
}: {
  id: string;
  name: string;
  size?: keyof typeof sizes;
}) {
  return (
    <span aria-hidden className={cn(box, "rounded-full", sizes[size], tint(id))}>
      {initials(name)}
    </span>
  );
}

/** A person is round. A room is a rounded square. */
export function ThreadAvatar({ thread, me }: { thread: TeamChatThread; me: string }) {
  if (thread.kind === "direct") {
    const id = otherPerson(thread, me)?.id ?? thread.id;
    return <PersonAvatar id={id} name={thread.name} size="md" />;
  }
  return (
    <span
      aria-hidden
      className={cn(
        box,
        "rounded-md",
        sizes.md,
        thread.kind === "team" ? "bg-dark text-mint" : tint(thread.id),
      )}
    >
      <IconUsers size={19} />
    </span>
  );
}
