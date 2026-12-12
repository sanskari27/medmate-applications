import type { ActionReducerMapBuilder, AsyncThunk } from "@reduxjs/toolkit";
import { markFailed, markPending, markSucceeded, type AsyncState } from "@/libs/types/asyncState";

type BindSide<State, Result, Arg> = {
  pending?: (state: State, arg: Arg) => void;
  fulfilled?: (state: State, payload: Result) => void;
};

export function bindAsync<State, Result, Arg, Config extends { rejectValue?: unknown }>(
  builder: ActionReducerMapBuilder<State>,
  thunk: AsyncThunk<Result, Arg, Config>,
  select: (state: State) => AsyncState<Result>,
  fallback: string,
  side?: BindSide<State, Result, Arg>,
) {
  builder
    .addCase(thunk.pending, (state, action) => {
      markPending(select(state as State));
      side?.pending?.(state as State, (action as { meta: { arg: Arg } }).meta.arg);
    })
    .addCase(thunk.fulfilled, (state, action) => {
      markSucceeded(select(state as State), action.payload);
      side?.fulfilled?.(state as State, action.payload);
    })
    .addCase(thunk.rejected, (state, action) => {
      const message = typeof action.payload === "string" ? action.payload : fallback;
      markFailed(select(state as State), message);
    });
}
