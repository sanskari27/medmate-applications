import { createAsyncThunk } from "@reduxjs/toolkit";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { LineBody } from "@/libs/utils/prep/model";
import { prepService } from "@/services/prep";
import { loadThunk } from "@/store/loadThunk";
import { reloadRecord } from "@/store/reloadRecord";
import { selectPrep } from "./prepSelectors";
export const fetchPreps = loadThunk(
  "prep/fetchList",
  (_: void) => prepService.list(),
  "Could not load lists.",
);
export const fetchPrep = loadThunk(
  "prep/fetchOne",
  (id: string) => prepService.read(id),
  "Could not load the list.",
);
export const searchPrepCatalog = loadThunk(
  "prep/search",
  (q: string) => prepService.search(q),
  "Could not load the list.",
);
export const exportPrep = loadThunk(
  "prep/export",
  (id: string) => prepService.exportCsv(id),
  "Could not export the list.",
);

export const createPrep = createAsyncThunk("prep/create", async (body: { name: string }, api) => {
  try {
    const created = await prepService.create(body.name);
    await api.dispatch(fetchPreps());
    return created;
  } catch (error) {
    return api.rejectWithValue(problemMessage(error, "Could not create the list."));
  }
});
export const renamePrep = createAsyncThunk(
  "prep/rename",
  async (arg: { id: string; name: string }, api) => {
    try {
      const renamed = await prepService.rename(arg.id, arg.name);
      await api.dispatch(fetchPreps());
      await api.dispatch(reloadRecord(fetchPrep, selectPrep, arg.id));
      return renamed;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not rename the list."));
    }
  },
);
export const savePrepLines = createAsyncThunk(
  "prep/lines",
  async (arg: { id: string; lines: LineBody[] }, api) => {
    try {
      const saved = await prepService.saveLines(arg.id, arg.lines);
      await api.dispatch(reloadRecord(fetchPrep, selectPrep, arg.id));
      return saved;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save the list."));
    }
  },
);
export const deletePrep = createAsyncThunk("prep/delete", async (id: string, api) => {
  try {
    await prepService.remove(id);
    await api.dispatch(fetchPreps());
    return null;
  } catch (error) {
    return api.rejectWithValue(problemMessage(error, "Could not delete the list."));
  }
});
