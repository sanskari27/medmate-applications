import { act, cleanup, renderHook } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { usePageLoad } from "./usePageLoad";

afterEach(cleanup);

it("keeps only the answer to the newest question", async () => {
  const answers: Record<string, (text: string) => void> = {};
  const work = (name: string) => new Promise<string>((done) => void (answers[name] = done));
  const { result, rerender } = renderHook(({ name }) => usePageLoad(work, name, "Broken"), {
    initialProps: { name: "Asha" },
  });
  rerender({ name: "Ravi" });
  await act(async () => answers.Ravi!("rows of Ravi"));
  await act(async () => answers.Asha!("rows of Asha"));
  expect(result.current.state).toMatchObject({ status: "succeeded", data: "rows of Ravi" });
});
