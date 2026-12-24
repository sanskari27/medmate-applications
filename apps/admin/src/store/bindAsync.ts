import type { ActionReducerMapBuilder, AsyncThunk } from "@reduxjs/toolkit";
import {
  argKey,
  markFailed,
  markPending,
  markSucceeded,
  type AsyncState,
} from "@/libs/types/asyncState";

type BindSide<State, Result, Arg> = {
  pending?: (state: State, arg: Arg) => void;
  fulfilled?: (state: State, payload: Result) => void;
};

/** The generic action type of a thunk hides its meta. */
function metaOf<Arg>(action: unknown) {
  return (action as { meta: { arg: Arg; requestId: string; loadedAt?: number } }).meta;
}

export function bindAsync<
  State,
  Result,
  Arg,
  Config extends { rejectValue?: unknown; fulfilledMeta?: unknown },
>(
  builder: ActionReducerMapBuilder<State>,
  thunk: AsyncThunk<Result, Arg, Config>,
  select: (state: State) => AsyncState<Result>,
  fallback: string,
  side?: BindSide<State, Result, Arg>,
) {
  builder
    .addCase(thunk.pending, (state, action) => {
      const meta = metaOf<Arg>(action);
      markPending(select(state as State), meta.requestId, argKey(meta.arg));
      side?.pending?.(state as State, meta.arg);
    })
    .addCase(thunk.fulfilled, (state, action) => {
      const meta = metaOf<Arg>(action);
      const slot = select(state as State);
      if (slot.requestId === meta.requestId) {
        markSucceeded(slot, action.payload, { key: argKey(meta.arg), loadedAt: meta.loadedAt });
      }
      side?.fulfilled?.(state as State, action.payload);
    })
    .addCase(thunk.rejected, (state, action) => {
      const slot = select(state as State);
      if (slot.requestId !== metaOf<Arg>(action).requestId) return;
      markFailed(slot, typeof action.payload === "string" ? action.payload : fallback);
    });
}
