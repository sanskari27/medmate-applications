import type { MessagesState } from "./messagesTypes";

type Tree = { messages: MessagesState };

export const selectChannels = (state: Tree) => state.messages.channels;
