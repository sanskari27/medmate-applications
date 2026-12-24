/** One page of a list, with the true number of rows. */
export type Paged = { page: number; size: number; total: number };

export type PageQuery = { page: number; size: number };

/** A list split by status. The server gives the pending rows oldest first. */
export type StatusQuery<Status extends string> = PageQuery & { status: Status | "all" };
