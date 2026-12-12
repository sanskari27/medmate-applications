import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { prepInitialState } from "./prepTypes";
import {
  createPrep,
  deletePrep,
  exportPrep,
  fetchPrep,
  fetchPreps,
  renamePrep,
  savePrepLines,
  searchPrepCatalog,
} from "./prepThunks";
const slice = createSlice({
  name: "prep",
  initialState: prepInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchPreps, (state) => state.list, "Could not load lists.");
    bindAsync(builder, fetchPrep, (state) => state.sheet, "Could not load the list.", {
      pending: (state, arg) => {
        state.sheetId = arg;
      },
    });
    bindAsync(builder, searchPrepCatalog, (state) => state.search, "Could not load the list.");
    bindAsync(builder, createPrep, (state) => state.create, "Could not create the list.");
    bindAsync(builder, renamePrep, (state) => state.rename, "Could not rename the list.");
    bindAsync(builder, savePrepLines, (state) => state.lines, "Could not save the list.");
    bindAsync(builder, deletePrep, (state) => state.remove, "Could not delete the list.");
    bindAsync(builder, exportPrep, (state) => state.exportCsv, "Could not export the list.");
  },
});
export const prepReducer = slice.reducer;
