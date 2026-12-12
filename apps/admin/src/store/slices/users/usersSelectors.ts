import type { UsersState } from "./usersTypes";

type Tree = { users: UsersState };
export const selectStaff = (state: Tree) => state.users.list;
export const selectStaffCreate = (state: Tree) => state.users.create;
export const selectStaffUpdate = (state: Tree) => state.users.update;
