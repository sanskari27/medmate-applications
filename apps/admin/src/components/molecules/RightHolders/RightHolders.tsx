import { useEffect } from "react";
import { Button } from "@medmate/ui";
import type { Right } from "@/libs/types";
import { rolesWith } from "@/libs/utils/roleGuide/model";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchRoleGuide, selectRoleGuide } from "@/store/slices/roleGuide";

/** Says which roles can open something, for a person whose role cannot. */
export function RightHolders({ what, right }: { what: string; right: Right }) {
  const dispatch = useAppDispatch();
  const guide = useAppSelector(selectRoleGuide);
  useEffect(() => {
    void dispatch(fetchRoleGuide());
  }, [dispatch]);

  if (guide.data) {
    return `${what} is for ${rolesWith(guide.data, right)}. Ask an admin if you need it for your work.`;
  }
  if (guide.status !== "failed") return "Looking up the roles that can open it";
  return (
    <span role="alert" className="inline-flex flex-wrap items-center gap-3">
      The roles that can open it could not be loaded.
      <Button
        type="button"
        size="sm"
        variant="line"
        onClick={() => void dispatch(fetchRoleGuide())}
      >
        Try again
      </Button>
    </span>
  );
}
