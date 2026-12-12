import { problemMessage } from "@/libs/utils/problemMessage";

export async function attempt<T>(
  work: () => Promise<T>,
  fallback: string,
  rejectWithValue: (message: string) => unknown,
): Promise<T> {
  try {
    return await work();
  } catch (error) {
    return rejectWithValue(problemMessage(error, fallback)) as unknown as T;
  }
}

/** The write must succeed. A failed reload leaves the list already on screen. */
export async function writeThen<T>(
  write: () => Promise<unknown>,
  read: () => Promise<T>,
  fallback: string,
  rejectWithValue: (message: string) => unknown,
): Promise<T | null> {
  try {
    await write();
  } catch (error) {
    return rejectWithValue(problemMessage(error, fallback)) as unknown as T;
  }
  try {
    return await read();
  } catch {
    return null;
  }
}
