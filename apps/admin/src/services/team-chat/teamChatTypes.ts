export type TeamChatPerson = {
  id: string;
  displayName: string;
  roleLabel: string;
};

export type TeamChatThread = {
  id: string;
  kind: "team" | "direct" | "group";
  name: string;
  unread: number;
  preview: string;
  lastMessageAt: string | null;
  members: TeamChatPerson[];
};

export type TeamChatMessage = {
  id: string;
  threadId: string;
  authorId: string;
  authorName: string;
  body: string;
  createdAt: string;
  editedAt: string | null;
  deleted: boolean;
  fileName: string | null;
  fileSize: number | null;
  seenCount: number;
  seenNames: string[];
};

export type TeamChatHit = {
  threadId: string;
  messageId: string;
  snippet: string;
  sender: string;
  createdAt: string;
};

export type TeamChatEvent = {
  type: string;
  threadId?: string;
  message?: TeamChatMessage;
  messageId?: string;
  accountId?: string;
  readAt?: string;
};
