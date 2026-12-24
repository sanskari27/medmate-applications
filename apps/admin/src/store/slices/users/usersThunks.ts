import { createAsyncThunk } from "@reduxjs/toolkit";
import type { PersonStep } from "@/libs/utils/users/model";
import { problemMessage } from "@/libs/utils/problemMessage";
import { usersService } from "@/services/users";
import { loadThunk } from "@/store/loadThunk";
import { reloadRecord } from "@/store/reloadRecord";
import { sessionCleared } from "@/store/slices/auth/authSlice";
import { selectPerson } from "./usersSelectors";

export const fetchStaff = loadThunk("users/fetchStaff", usersService.list, "Could not load staff");

export const fetchPerson = loadThunk(
  "users/fetchPerson",
  usersService.person,
  "Could not open this person",
);

type Tree = { auth: { session: { account: { id: string } } | null } };

export const actOnPerson = createAsyncThunk(
  "users/act",
  async ({ id, step }: { id: string; step: PersonStep }, api) => {
    const me = (api.getState() as Tree).auth.session?.account.id;
    try {
      const answer = await usersService.act(id, step);
      // The server has ended this session too.
      if (step.kind === "endSessions" && id === me) api.dispatch(sessionCleared());
      return answer;
    } catch (error) {
      return api.rejectWithValue(problemMessage(error, "Could not save this change"));
    } finally {
      // Also after a refusal, because the account has then often changed.
      await api.dispatch(reloadRecord(fetchPerson, selectPerson, id));
    }
  },
);
