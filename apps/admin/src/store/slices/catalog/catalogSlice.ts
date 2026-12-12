import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { catalogInitialState } from "./catalogTypes";
import { fetchCatalog, fetchProduct, saveProduct } from "./catalogThunks";
const slice = createSlice({
  name: "catalog",
  initialState: catalogInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchCatalog, (state) => state.list, "Could not load the catalog", {
      pending: (state, arg) => {
        state.listArgs = arg;
      },
    });
    bindAsync(builder, fetchProduct, (state) => state.product, "Product was not found");
    bindAsync(builder, saveProduct, (state) => state.save, "Could not save this product");
  },
});
export const catalogReducer = slice.reducer;
