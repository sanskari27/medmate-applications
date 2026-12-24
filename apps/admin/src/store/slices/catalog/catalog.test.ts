import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { emptyFilters } from "@/libs/utils/catalog/model";
import { catalogService } from "@/services/catalog";
import { catalogReducer } from "./catalogSlice";
import { fetchCatalog, fetchProduct, saveProduct } from "./catalogThunks";
vi.mock("@/services/catalog", () => ({
  catalogService: { list: vi.fn(), readProduct: vi.fn(), saveProduct: vi.fn() },
}));
const list = {
  drug: { items: [], page: 1, size: 25, total: 0 },
  fmcg: { items: [], page: 1, size: 25, total: 0 },
};
describe("catalog slice", () => {
  it("stores the catalog after a successful load", async () => {
    vi.mocked(catalogService.list).mockResolvedValue(list as never);
    const store = configureStore({ reducer: { catalog: catalogReducer } });
    await store.dispatch(fetchCatalog({ ...emptyFilters, page: 1, size: 25 }));
    expect(store.getState().catalog.list.status).toBe("succeeded");
  });
  it("stores the problem detail when the load fails", async () => {
    vi.mocked(catalogService.list).mockRejectedValue({ detail: "Not available" });
    const store = configureStore({ reducer: { catalog: catalogReducer } });
    await store.dispatch(fetchCatalog({ ...emptyFilters, page: 1, size: 25 }));
    expect(store.getState().catalog.list.error).toBe("Not available");
  });

  it("refreshes the list and the product after a save", async () => {
    vi.mocked(catalogService.list).mockResolvedValue(list as never);
    vi.mocked(catalogService.readProduct).mockResolvedValue(list as never);
    vi.mocked(catalogService.saveProduct).mockResolvedValue(list as never);
    const query = { ...emptyFilters, page: 1, size: 25 };
    const store = configureStore({ reducer: { catalog: catalogReducer } });
    await store.dispatch(fetchCatalog(query));
    await store.dispatch(fetchProduct("d1"));
    await store.dispatch(saveProduct({ kind: "drug", productId: "d1", body: {} }));
    expect(catalogService.readProduct).toHaveBeenCalledTimes(2);
    const fresh = configureStore({ reducer: { catalog: catalogReducer } });
    await fresh.dispatch(saveProduct({ kind: "fmcg", body: {} }));
    expect(fresh.getState().catalog.save.status).toBe("succeeded");
    vi.mocked(catalogService.saveProduct).mockRejectedValue(new Error("down"));
    await fresh.dispatch(saveProduct({ kind: "fmcg", body: {} }));
    expect(fresh.getState().catalog.save.error).toBe("Could not save this product");
  });
});
