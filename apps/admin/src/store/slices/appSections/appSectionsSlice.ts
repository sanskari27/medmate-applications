import { createSlice } from "@reduxjs/toolkit";
import { bindAsync } from "@/store/bindAsync";
import { appSectionsInitialState } from "./appSectionsTypes";
import { fetchAppSections, saveAppSection } from "./appSectionsThunks";
const slice = createSlice({
  name: "appSections",
  initialState: appSectionsInitialState,
  reducers: {},
  extraReducers: (builder) => {
    bindAsync(builder, fetchAppSections, (state) => state.list, "Could not load sections");
    bindAsync(builder, saveAppSection, (state) => state.save, "Could not save this section");
  },
});
export const appSectionsReducer = slice.reducer;
