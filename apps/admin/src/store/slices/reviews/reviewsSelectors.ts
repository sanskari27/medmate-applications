import type { ReviewsState } from "./reviewsTypes";
type Tree = { reviews: ReviewsState };
export const selectApplications = (state: Tree) => state.reviews.list;
export const selectApplication = (state: Tree) => state.reviews.detail;
