import type {
  RiderDetail,
  RiderFilter,
  RiderPage,
  StaffWorkRates,
} from "@/libs/utils/riders/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { RiderReview } from "@/services/riders";

export type RiderListArgs = { page: number; size: number; status?: RiderFilter };

export type RidersState = {
  list: AsyncState<RiderPage>;
  listArgs: RiderListArgs | null;
  detail: AsyncState<RiderDetail>;
  review: AsyncState<RiderReview>;
  rates: AsyncState<StaffWorkRates>;
};

export const ridersInitialState: RidersState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  review: idle(),
  rates: idle(),
};
