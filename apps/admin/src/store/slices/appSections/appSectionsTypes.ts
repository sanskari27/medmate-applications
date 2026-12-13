import type { AppSection, AppSectionList } from "@/libs/utils/appSections/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
export type AppSectionsState = {
  list: AsyncState<AppSectionList>;
  categories: AsyncState<{ categories: string[] }>;
  save: AsyncState<{ section: AppSection }>;
};
export const appSectionsInitialState: AppSectionsState = {
  list: idle(),
  categories: idle(),
  save: idle(),
};
