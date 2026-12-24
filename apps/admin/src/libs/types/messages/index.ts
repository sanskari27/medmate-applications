import type { Paged, PageQuery } from "../paged";

export type ChannelKey = "email" | "sms" | "push";

export type MessageState = "waiting" | "sent" | "failed";

/** One message of the send log. It never holds the text or a code. */
export type MessageRow = {
  id: string;
  at: string;
  channel: ChannelKey;
  type: string;
  /** Masked by the server. */
  receiver: string;
  state: MessageState;
  error: string | null;
  recordType: string | null;
  recordId: string | null;
  attempts: number;
  nextTryAt: string | null;
  endedAt: string | null;
  /** When a sign-in code was used. */
  usedAt: string | null;
};

export type MessagePage = Paged & { rows: MessageRow[] };

/** An empty text is no filter. */
export type MessageSearch = PageQuery & {
  /** A full phone number or email address. It goes only into a request body. */
  phone: string;
  record: string;
  channel: string;
  state: string;
  type: string;
};

export type ChannelCount = { sent: number; failed: number; failedPercent: number | null };

/** The server decides it, see `ChannelRules.state` there. */
export type ChannelState = "not_set_up" | "no_messages" | "works" | "some_fail" | "fails";

export type ChannelHealth = {
  channel: ChannelKey;
  state: ChannelState;
  last15: ChannelCount;
  last24: ChannelCount;
  waiting: number;
  /** Emails that wait although a try failed, or for too long. */
  stuck: number;
  oldestWaitingAt: string | null;
  lastSuccessAt: string | null;
  failingSince: string | null;
};
