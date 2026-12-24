import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { CatalogKind } from "@/libs/utils/catalog/model";
import { catalogService, type CatalogQuery } from "@/services/catalog";
import { loadThunk } from "@/store/loadThunk";
import { reloadRecord } from "@/store/reloadRecord";
import { selectCatalogProduct } from "./catalogSelectors";
import type { CatalogState } from "./catalogTypes";

export const fetchCatalog = loadThunk(
  "catalog/fetchList",
  (query: CatalogQuery) => catalogService.list(query),
  "Could not load the catalog",
);
export const fetchProduct = loadThunk(
  "catalog/fetchOne",
  (productId: string) => catalogService.readProduct(productId),
  "Product was not found",
);
export const saveProduct = createAsyncThunk(
  "catalog/save",
  async (arg: { kind: CatalogKind; productId?: string; body: Record<string, unknown> }, api) => {
    try {
      const saved = await catalogService.saveProduct(arg.kind, arg.body, arg.productId);
      const query = (api.getState() as { catalog: CatalogState }).catalog.listArgs;
      if (query) await api.dispatch(fetchCatalog(query));
      if (arg.productId)
        await api.dispatch(reloadRecord(fetchProduct, selectCatalogProduct, arg.productId));
      return saved;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save this product"));
    }
  },
);
