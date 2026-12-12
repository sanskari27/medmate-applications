import type { PlatformStaff } from "@/libs/utils/users/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type UsersState = {
  list: AsyncState<PlatformStaff[]>;
  create: AsyncState<PlatformStaff>;
  update: AsyncState<PlatformStaff>;
};

export const usersInitialState: UsersState = {
  list: idle(),
  create: idle(),
  update: idle(),
};
