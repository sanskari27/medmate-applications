import type { AlertEmail, RecoveryStatus } from "@/libs/types/account";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type AccountState = {
  email: AsyncState<AlertEmail>;
  recovery: AsyncState<RecoveryStatus>;
};

export const accountInitialState: AccountState = { email: idle(), recovery: idle() };
