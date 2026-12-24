import type { Right } from "../api.types";

export type GuideRole = { key: string; label: string };

/** One right, for example `payouts:act`, and the keys of the roles that hold it. */
export type GuideRight = { key: Right | "system:read"; area: string; roles: string[] };

export type RoleGuide = { roles: GuideRole[]; rights: GuideRight[] };
