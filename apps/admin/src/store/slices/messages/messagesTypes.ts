import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { ChannelHealth } from "@/libs/types/messages";

/** The send log is not here: it holds what one person was searched for. See `usePageLoad`. */
export type MessagesState = { channels: AsyncState<ChannelHealth[]> };

export const messagesInitialState: MessagesState = { channels: idle() };
