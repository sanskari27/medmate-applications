import type {
  RiderDetail,
  RiderPage,
  RiderStatus,
  RiderWorkRates,
} from "@/libs/utils/riders/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { RiderReview } from "@/services/riders";

export type RiderListArgs = { page: number; size: number; status?: RiderStatus };

export type RidersState = {
  list: AsyncState<RiderPage>;
  listArgs: RiderListArgs | null;
  detail: AsyncState<RiderDetail>;
  review: AsyncState<RiderReview>;
  rates: AsyncState<RiderWorkRates>;
  saveRates: AsyncState<RiderWorkRates>;
};

export const ridersInitialState: RidersState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  review: idle(),
  rates: idle(),
  saveRates: idle(),
};
