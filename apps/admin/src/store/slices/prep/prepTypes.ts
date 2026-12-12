import type {
  PrepCreatedResponse,
  PrepListResponse,
  PrepOneResponse,
  SearchResponse,
} from "@/libs/utils/prep/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
export type PrepState = {
  list: AsyncState<PrepListResponse>;
  sheet: AsyncState<PrepOneResponse>;
  sheetId: string | null;
  create: AsyncState<PrepCreatedResponse>;
  rename: AsyncState<PrepCreatedResponse>;
  lines: AsyncState<PrepOneResponse>;
  remove: AsyncState<null>;
  search: AsyncState<SearchResponse>;
  exportCsv: AsyncState<string>;
};
export const prepInitialState: PrepState = {
  list: idle(),
  sheet: idle(),
  sheetId: null,
  create: idle(),
  rename: idle(),
  lines: idle(),
  remove: idle(),
  search: idle(),
  exportCsv: idle(),
};
