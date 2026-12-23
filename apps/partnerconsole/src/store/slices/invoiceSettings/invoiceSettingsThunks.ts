import { createAsyncThunk, type ActionReducerMapBuilder } from "@reduxjs/toolkit";
import type {
  InvoiceSaveResult,
  InvoiceSettingsView,
} from "@/libs/utils/invoiceSettingsUtils/model";
import {
  beginList,
  beginTask,
  fail,
  rejectedText,
  succeed,
  succeedTask,
} from "@/libs/types/asyncState";
import { problemMessage } from "@/libs/utils/problemMessage";
import { readInvoiceSettings, updateInvoiceSettings } from "@/services/invoiceSettings";
import { attempt } from "@/store/attempt";
import type { InvoiceSettingsState } from "./invoiceSettingsSlice";

export const loadInvoiceSettings = createAsyncThunk<
  InvoiceSettingsView,
  void,
  { rejectValue: string }
>("invoiceSettings/load", (_arg, thunkApi) =>
  attempt(() => readInvoiceSettings(), "Could not load invoice settings", thunkApi.rejectWithValue),
);

export const saveInvoiceSettings = createAsyncThunk<
  InvoiceSaveResult,
  FormData,
  { rejectValue: string }
>("invoiceSettings/save", async (body, thunkApi) => {
  try {
    const saved = await updateInvoiceSettings(body);
    void thunkApi.dispatch(loadInvoiceSettings());
    return saved;
  } catch (error) {
    return thunkApi.rejectWithValue(
      problemMessage(error, "Could not save invoice settings"),
    ) as unknown as InvoiceSaveResult;
  }
});

export function bindInvoiceSettings(builder: ActionReducerMapBuilder<InvoiceSettingsState>) {
  builder
    .addCase(loadInvoiceSettings.pending, (state) => beginList(state.settings))
    .addCase(loadInvoiceSettings.fulfilled, (state, action) =>
      succeed(state.settings, action.payload),
    )
    .addCase(loadInvoiceSettings.rejected, (state, action) => {
      fail(state.settings, rejectedText(action.payload, "Could not load invoice settings"));
    })
    .addCase(saveInvoiceSettings.pending, (state) => beginTask(state.save))
    .addCase(saveInvoiceSettings.fulfilled, (state, action) => {
      succeedTask(state.save);
      if (!state.settings.data) return;
      state.settings.data = {
        ...state.settings.data,
        template: action.payload.template,
        accent: action.payload.accent,
        title: action.payload.title,
        prefix: action.payload.prefix,
        signatory: action.payload.signatory,
        bankLine: action.payload.bankLine,
        showBank: action.payload.showBank,
        terms: action.payload.terms,
        showLogo: action.payload.showLogo,
        showStamp: action.payload.showStamp,
        logo: action.payload.logo,
        signature: action.payload.signature,
      };
    })
    .addCase(saveInvoiceSettings.rejected, (state, action) => {
      fail(state.save, rejectedText(action.payload, "Could not save invoice settings"));
    });
}
