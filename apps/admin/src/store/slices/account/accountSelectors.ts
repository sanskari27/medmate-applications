import type { AccountState } from "./accountTypes";

type Tree = { account: AccountState };

export const selectAlertEmail = (state: Tree) => state.account.email;
export const selectRecovery = (state: Tree) => state.account.recovery;
