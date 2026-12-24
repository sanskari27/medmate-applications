import { useRef, useState } from "react";
import { problemMessage } from "@/libs/utils/problemMessage";

type State = { busy: boolean; error: string | null; notice: string | null };

const IDLE: State = { busy: false, error: null, notice: null };

/**
 * Runs one action at a time, and keeps its result for the page or the dialog.
 * `run` answers false when it failed or when another action still runs.
 */
export function useAction(failed = "Could not save this change") {
  const [state, setState] = useState(IDLE);
  const running = useRef(false);

  async function run<Result>(
    work: () => Promise<Result>,
    notice?: string | ((result: Result) => string),
  ): Promise<boolean> {
    if (running.current) return false;
    running.current = true;
    setState({ ...IDLE, busy: true });
    try {
      const result = await work();
      setState({
        ...IDLE,
        notice: typeof notice === "function" ? notice(result) : (notice ?? null),
      });
      return true;
    } catch (error) {
      setState({ ...IDLE, error: problemMessage(error, failed) });
      return false;
    } finally {
      running.current = false;
    }
  }

  return { ...state, run, clear: () => setState(IDLE) };
}
