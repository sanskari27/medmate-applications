import type { ThunkAction, UnknownAction } from "@reduxjs/toolkit";
import { argKey, type AsyncState } from "@/libs/types/asyncState";

type Work<Result> = ThunkAction<Promise<Result>, unknown, unknown, UnknownAction>;

/**
 * Loads a record again after a saved action, but only while its slot still belongs to it.
 * The person may have opened another record in the meantime, and a plain load would take its place.
 */
export function reloadRecord<State>(
  load: (id: string) => Work<unknown>,
  select: (state: State) => AsyncState<unknown>,
  id: string,
): Work<void> {
  return async (dispatch, getState) => {
    if (select(getState() as State).asked === argKey(id)) await dispatch(load(id));
  };
}
