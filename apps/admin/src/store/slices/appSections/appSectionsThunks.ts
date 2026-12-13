import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { SectionSaveBody } from "@/libs/utils/appSections/model";
import { appSectionsService } from "@/services/appSections";
import { loadThunk } from "@/store/loadThunk";

export const fetchAppSections = loadThunk(
  "appSections/fetchList",
  (_: void) => appSectionsService.list(),
  "Could not load sections",
);
export const fetchCatalogCategories = loadThunk(
  "appSections/categories",
  (_: void) => appSectionsService.categories(),
  "Could not load sections",
);
export const saveAppSection = createAsyncThunk(
  "appSections/save",
  async (arg: { id?: string; body: SectionSaveBody }, api) => {
    try {
      const saved = await appSectionsService.save(arg.body, arg.id);
      await api.dispatch(fetchAppSections());
      return saved;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save this section"));
    }
  },
);
