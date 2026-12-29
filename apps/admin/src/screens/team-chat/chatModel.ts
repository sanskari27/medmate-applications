import type { TeamChatMessage, TeamChatPerson, TeamChatThread } from "@/services/team-chat";
import { addDays, displayDateTime, isoToKolkataInput } from "@/libs/utils/dateUtils";

/** From this width the chats stand beside the conversation. The classes use the same number. */
export const SPLIT = 900;
export const TEXT_MAX = 4000;
const FILE_MAX = 10 * 1024 * 1024;
const TOGETHER_MS = 5 * 60_000;

export type Draft = { text: string; file: File | null };
export const NO_DRAFT: Draft = { text: "", file: null };

const NONE: never[] = [];

/** An answer that is not a list must not break the page. */
export function listOf<T>(data: T[] | null): T[] {
  return Array.isArray(data) ? data : NONE;
}

export function initials(name: string): string {
  const words = name.trim().split(/\s+/);
  return [...words.slice(0, 1), ...words.slice(1).slice(-1)]
    .map((word) => Array.from(word).slice(0, 1).join(""))
    .join("")
    .toUpperCase();
}

const TINTS = [
  "bg-teal-bg text-[#155e6a]",
  "bg-amber-bg text-amber-ink",
  "bg-blue-bg text-[#1d4ed8]",
  "bg-rose-bg text-rose-ink",
  "bg-[#d5ebde] text-[#1f6440]",
  "bg-[#ece8fb] text-[#5b3fb8]",
];

/** The same person has the same colour everywhere. */
export function tint(id: string): string {
  const sum = Array.from(id).reduce((total, letter) => total + letter.charCodeAt(0), 0);
  return TINTS[sum % TINTS.length]!;
}

export function otherPerson(thread: TeamChatThread, me: string): TeamChatPerson | undefined {
  return thread.kind === "direct" ? thread.members.find((person) => person.id !== me) : undefined;
}

const dayOf = (value: string) => isoToKolkataInput(value).slice(0, 10);

export function clock(value: string): string {
  return isoToKolkataInput(value).slice(11);
}

export function dayLabel(value: string, now = Date.now()): string {
  const day = dayOf(value);
  const today = dayOf(new Date(now).toISOString());
  if (day === today) return "Today";
  return day === addDays(today, -1) ? "Yesterday" : displayDateTime(day);
}

export function listTime(value: string | null, now = Date.now()): string {
  if (!value) return "";
  const label = dayLabel(value, now);
  return label === "Today" ? clock(value) : label;
}

export function sizeLabel(bytes: number): string {
  const mb = 1024 * 1024;
  return bytes < mb
    ? `${Math.max(1, Math.round(bytes / 1024))} KB`
    : `${(bytes / mb).toFixed(1)} MB`;
}

/** The server drops an empty file without a word, so both limits are checked here. */
export function fileProblem(file: File): string | null {
  if (file.size === 0) return "That file is empty.";
  return file.size > FILE_MAX ? "A file can be at most 10 MB." : null;
}

export type ChatRow = {
  message: TeamChatMessage;
  /** The day, on its first message. */
  day: string | null;
  /** The first of several messages that one person wrote together. */
  first: boolean;
};

export function chatRows(messages: TeamChatMessage[]): ChatRow[] {
  return messages.map((message, index) => {
    const before = messages[index - 1];
    const newDay = !before || dayOf(before.createdAt) !== dayOf(message.createdAt);
    return {
      message,
      day: newDay ? dayLabel(message.createdAt) : null,
      first:
        newDay ||
        before.authorId !== message.authorId ||
        Date.parse(message.createdAt) - Date.parse(before.createdAt) > TOGETHER_MS,
    };
  });
}

/** A search answers with the whole message. This cuts it around the match. */
export function aroundMatch(text: string, query: string): [string, string, string] {
  const at = text.toLowerCase().indexOf(query.toLowerCase());
  if (at < 0) return [text, "", ""];
  const from = Math.max(0, at - 24);
  const end = at + query.length;
  return [(from ? "…" : "") + text.slice(from, at), text.slice(at, end), text.slice(end)];
}
