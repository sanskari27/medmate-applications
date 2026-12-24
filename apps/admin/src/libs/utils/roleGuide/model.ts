import type { Right } from "@/libs/types";
import type { RoleGuide } from "@/libs/types/roleGuide";

const KINDS: Record<string, string> = { read: "Read", prepare: "Prepare", act: "Act" };

export type GuideRow = { area: string; cells: string[] };

/** One row for each area. A cell joins what the role can do there, or is empty. */
export function guideRows(guide: RoleGuide): GuideRow[] {
  const areas = [...new Set(guide.rights.map((right) => right.area))];
  return areas.map((area) => ({
    area,
    cells: guide.roles.map((role) =>
      guide.rights
        .filter((right) => right.area === area && right.roles.includes(role.key))
        .map((right) => KINDS[right.key.split(":")[1]])
        .join(", "),
    ),
  }));
}

/** The labels of the roles that hold a right, as one phrase: "Finance, Compliance or Admin". */
export function rolesWith(guide: RoleGuide, right: Right): string {
  const keys = guide.rights.find((item) => item.key === right)?.roles ?? [];
  const labels = guide.roles.filter((role) => keys.includes(role.key)).map((role) => role.label);
  if (labels.length < 2) return labels.join("");
  return `${labels.slice(0, -1).join(", ")} or ${labels[labels.length - 1]}`;
}
