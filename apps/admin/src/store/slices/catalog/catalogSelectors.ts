import type { CatalogState } from "./catalogTypes";
type Tree = { catalog: CatalogState };
export const selectCatalog = (state: Tree) => state.catalog.list;
export const selectCatalogProduct = (state: Tree) => state.catalog.product;
export const selectCatalogSave = (state: Tree) => state.catalog.save;
