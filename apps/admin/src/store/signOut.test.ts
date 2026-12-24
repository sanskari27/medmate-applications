import { afterEach, describe, expect, it, vi } from "vitest";
import { signInAs } from "../../test-rights";
import { json, serve } from "../../test-page";
import { createAppStore, rootReducer, type RootState } from "@/store";
import {
  confirmEmail,
  fetchAlertEmail,
  fetchRecoveryStatus,
  sendEmailCode,
} from "@/store/slices/account";
import { fetchQueueCount } from "@/store/slices/queues";
import { fetchWorkRates } from "@/store/slices/riders";
import { sessionCleared } from "@/store/slices/auth";
import { actOnPerson, fetchPerson, fetchStaff } from "@/store/slices/users";

afterEach(() => {
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

const asha = { id: "1", phone: "9800011122", displayName: "Asha", subtypes: [], disabled: false };

describe("signing out", () => {
  it("empties every slice, so that the next person at this browser sees nothing", () => {
    const empty = createAppStore().getState();
    const full = Object.fromEntries(
      Object.keys(empty).map((slice) => [slice, { list: { data: asha } }]),
    ) as unknown as RootState;
    expect(rootReducer(full, sessionCleared())).toEqual(empty);
  });

  it("drops an answer that arrives after it", async () => {
    signInAs("admin");
    const answers: ((response: Response) => void)[] = [];
    serve(() => new Promise<Response>((done) => void answers.push(done)));
    const store = createAppStore();
    const address = { email: "asha@shop.in", waiting: null };
    const running = [
      store.dispatch(fetchAlertEmail()),
      store.dispatch(sendEmailCode("asha@shop.in")),
      store.dispatch(confirmEmail("123456")),
      store.dispatch(fetchWorkRates()),
      store.dispatch(fetchQueueCount("cases")),
      store.dispatch(fetchRecoveryStatus()),
      store.dispatch(fetchStaff({ state: "", role: "", page: 1, size: 25 })),
      store.dispatch(fetchPerson("1")),
      store.dispatch(actOnPerson({ id: "1", step: { kind: "enable", reason: "Back" } })),
    ];
    await vi.waitFor(() => expect(answers).toHaveLength(running.length));
    store.dispatch(sessionCleared());
    answers.forEach((answer) => answer(json({ ...asha, ...address, rows: [], total: 4 })));
    await Promise.all(running);
    expect(store.getState()).toEqual(rootReducer(undefined, sessionCleared()));

    // The next person is not in the way of the one before.
    const next = store.dispatch(fetchAlertEmail());
    await vi.waitFor(() => expect(answers).toHaveLength(running.length + 1));
    answers.at(-1)!(json({ email: "ravi@shop.in", waiting: null }));
    await next;
    expect(store.getState().account.email.data?.email).toBe("ravi@shop.in");
  });
});
