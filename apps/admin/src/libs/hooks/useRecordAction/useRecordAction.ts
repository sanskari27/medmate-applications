import { useAction } from "@/libs/hooks/useAction";
import { useAppDispatch } from "@/store";
import { reloadRecord } from "@/store/reloadRecord";

/**
 * `useAction` for a record that is open. It loads the record again after each action, also after a
 * refused one, because somebody else has then often changed it.
 */
export function useRecordAction<State>(
  load: Parameters<typeof reloadRecord<State>>[0],
  select: Parameters<typeof reloadRecord<State>>[1],
  id: string,
) {
  const dispatch = useAppDispatch();
  // Without an answer the action can have worked, and with money a second try is dangerous.
  const action = useAction(
    "No answer came. Check the state on this page before you do anything else.",
  );

  function change<Result>(
    work: () => Promise<Result>,
    notice: string | ((result: Result) => string),
  ) {
    return action.run(async () => {
      try {
        return await work();
      } finally {
        await dispatch(reloadRecord(load, select, id));
      }
    }, notice);
  }

  return { ...action, change };
}
