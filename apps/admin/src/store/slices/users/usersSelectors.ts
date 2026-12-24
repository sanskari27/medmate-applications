import type { UsersState } from "./usersTypes";

type Tree = { users: UsersState };
export const selectStaff = (state: Tree) => state.users.list;
export const selectPerson = (state: Tree) => state.users.person;
