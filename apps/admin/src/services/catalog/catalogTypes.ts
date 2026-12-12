export type {
  CatalogFilters,
  CatalogKind,
  CatalogList,
  ProductsResponse,
} from "@/libs/utils/catalog/model";

export type CatalogQuery = import("@/libs/utils/catalog/model").CatalogFilters & {
  page: number;
  size: number;
};
