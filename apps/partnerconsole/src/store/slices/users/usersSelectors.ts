import type { UsersState } from "./usersSlice";

export const selectUsers = (state: { users: UsersState }) => state.users.list;
export const selectUsersSave = (state: { users: UsersState }) => state.users.save;
