import type { CatalogList, ProductsResponse } from "@/libs/utils/catalog/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { CatalogQuery } from "@/services/catalog";
export type CatalogState = {
  list: AsyncState<CatalogList>;
  listArgs: CatalogQuery | null;
  product: AsyncState<ProductsResponse>;
  save: AsyncState<ProductsResponse>;
};
export const catalogInitialState: CatalogState = {
  list: idle(),
  listArgs: null,
  product: idle(),
  save: idle(),
};
