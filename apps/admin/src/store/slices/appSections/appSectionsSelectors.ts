import type { AppSectionsState } from "./appSectionsTypes";
type Tree = { appSections: AppSectionsState };
export const selectAppSections = (state: Tree) => state.appSections.list;
export const selectCatalogCategories = (state: Tree) => state.appSections.categories;
export const selectAppSectionSave = (state: Tree) => state.appSections.save;
export const selectAppSectionDelete = (state: Tree) => state.appSections.remove;
