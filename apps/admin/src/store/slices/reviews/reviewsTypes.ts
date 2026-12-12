import type { ApplicationDetail } from "@/libs/types/reviews";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { ApplicationPage } from "@/services/reviews";

export type ReviewsState = {
  list: AsyncState<ApplicationPage>;
  listArgs: { page: number; size: number } | null;
  detail: AsyncState<ApplicationDetail>;
  decide: AsyncState<string>;
};

export const reviewsInitialState: ReviewsState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  decide: idle(),
};
