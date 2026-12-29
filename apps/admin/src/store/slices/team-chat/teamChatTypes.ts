import type {
  TeamChatHit,
  TeamChatMessage,
  TeamChatPerson,
  TeamChatThread,
} from "@/services/team-chat";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type TeamChatState = {
  people: AsyncState<TeamChatPerson[]>;
  threads: AsyncState<TeamChatThread[]>;
  messages: AsyncState<TeamChatMessage[]>;
  hits: AsyncState<TeamChatHit[]>;
  tick: number;
};

export const teamChatInitialState: TeamChatState = {
  people: idle(),
  threads: idle(),
  messages: idle(),
  hits: idle(),
  tick: 0,
};
