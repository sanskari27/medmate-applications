import { useState } from "react";
import type { AsyncState } from "@/libs/types/asyncState";

/**
 * Hides what the store kept from an earlier visit until the server answers.
 * For a page that copies its record into fields: with old fields, "Save" would write over
 * the changes that a colleague made in the meantime.
 */
export function useFresh<T>(state: AsyncState<T>): AsyncState<T> {
  const [old] = useState(state.data);
  return state.data === old ? { ...state, data: null } : state;
}
