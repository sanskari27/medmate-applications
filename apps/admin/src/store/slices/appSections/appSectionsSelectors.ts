import type { AppSectionsState } from "./appSectionsTypes";
type Tree = { appSections: AppSectionsState };
export const selectAppSections = (state: Tree) => state.appSections.list;
export const selectAppSectionSave = (state: Tree) => state.appSections.save;
