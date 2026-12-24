import type { StaffPage, StaffPerson } from "@/libs/utils/users/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type UsersState = {
  list: AsyncState<StaffPage>;
  person: AsyncState<StaffPerson>;
};

export const usersInitialState: UsersState = { list: idle(), person: idle() };
