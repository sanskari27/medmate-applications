import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { appSectionsInitialState } from "./appSectionsTypes";
import {
  deleteAppSection,
  fetchAppSections,
  fetchCatalogCategories,
  saveAppSection,
} from "./appSectionsThunks";
const slice = createSlice({
  name: "appSections",
  initialState: appSectionsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchAppSections, (state) => state.list, "Could not load sections");
    bindAsync(
      builder,
      fetchCatalogCategories,
      (state) => state.categories,
      "Could not load sections",
    );
    bindAsync(builder, saveAppSection, (state) => state.save, "Could not save this section");
    bindAsync(builder, deleteAppSection, (state) => state.remove, "Could not delete this section");
  },
});
export const appSectionsReducer = slice.reducer;
