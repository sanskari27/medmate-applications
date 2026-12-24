import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { DecisionBody } from "@/libs/types/reviews";
import type { DecisionRoute } from "@/libs/utils/reviews/reviewModel";
import { reviewsService } from "@/services/reviews";
import { loadThunk } from "@/store/loadThunk";
import { reloadRecord } from "@/store/reloadRecord";
import { selectApplication } from "./reviewsSelectors";
import type { ReviewsState } from "./reviewsTypes";

export const fetchApplications = loadThunk(
  "reviews/fetchApplications",
  (query: { page: number; size: number }) => reviewsService.listApplications(query),
  "Could not load applications",
);

export const fetchApplication = loadThunk(
  "reviews/fetchApplication",
  (id: string) => reviewsService.applicationDetail(id),
  "Could not open this application",
);

export const decideApplication = createAsyncThunk(
  "reviews/decide",
  async (arg: { id: string; route: DecisionRoute; body: DecisionBody }, api) => {
    try {
      await reviewsService.decide(arg.id, arg.route, arg.body);
      const args = (api.getState() as { reviews: ReviewsState }).reviews.listArgs ?? {
        page: 1,
        size: 25,
      };
      await api.dispatch(fetchApplications(args));
      await api.dispatch(reloadRecord(fetchApplication, selectApplication, arg.id));
      return arg.id;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save this decision"));
    }
  },
);

export const readReviewDocument = loadThunk(
  "reviews/readDocument",
  (url: string) => reviewsService.readDocument(url),
  "Could not open this file",
);
