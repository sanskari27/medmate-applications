import type { ComponentProps } from "react";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { Loaded } from "@/components/molecules/PageStates";
import { WhyList } from "@/components/molecules/WhyList";
import { useLoad } from "@/libs/hooks/useLoad";
import type { WhyQuery } from "@/libs/types/approvals";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchWhy, selectWhy } from "@/store/slices/approvals";
import { useCan } from "@/store/slices/auth";

/**
 * Sends an action to a second person. It says why one is needed, as the approver reads it, who
 * decides, and where the state can be seen.
 */
export function ApprovalDialog({
  action,
  title,
  children,
  ...dialog
}: Pick<
  ComponentProps<typeof ActionDialog>,
  "title" | "children" | "busy" | "error" | "onConfirm" | "onClose"
> & {
  /** What will be asked for, so that the server can say why it needs a second person. */
  action: WhyQuery;
}) {
  const dispatch = useAppDispatch();
  const why = useAppSelector(selectWhy);
  const reload = useLoad(() => dispatch(fetchWhy(action)), action);
  const admin = useCan()("approvals:act");
  return (
    <ActionDialog
      title={title}
      confirm="Send for approval"
      reason={{ hint: "The admin who decides reads this.", limit: 500 }}
      secondPerson={`${
        admin
          ? `Another admin decides this. If you are the only active admin, it runs by itself${
              why.data ? ` after ${why.data.onlyAdminWaits} hours` : " later"
            }, and you can stop it until then.`
          : "An admin decides this."
      } Nothing changes before that. You see the state on the page My requests.`}
      {...dialog}
    >
      {children}
      <Loaded
        state={why}
        arg={action}
        loading="Looking up why a second person is needed"
        failed="Could not load why a second person is needed"
        onRetry={reload}
      >
        {(data) => (
          <WhyList
            why={data}
            amount={action.amount ?? null}
            at={new Date(why.loadedAt!).toISOString()}
          />
        )}
      </Loaded>
    </ActionDialog>
  );
}
