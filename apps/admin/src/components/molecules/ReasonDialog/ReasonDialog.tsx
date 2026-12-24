import type { ComponentProps } from "react";
import { ActionDialog } from "@/components/molecules/ActionDialog";
import { Notice } from "@/components/molecules/Notice";
import { useLoad } from "@/libs/hooks/useLoad";
import type { CodedReason, ReasonArea } from "@/libs/types/approvals";
import { useAppDispatch, useAppSelector } from "@/store";
import { fetchReasonCodes, selectReasonCodes } from "@/store/slices/approvals";

/** An `ActionDialog` whose reason is a code from the list of the server, with a note. */
export function ReasonDialog({
  area,
  error,
  onConfirm,
  ...dialog
}: Omit<ComponentProps<typeof ActionDialog>, "reason" | "onConfirm"> & {
  area: ReasonArea;
  onConfirm: (reason: CodedReason) => void;
}) {
  const dispatch = useAppDispatch();
  const list = useAppSelector(selectReasonCodes);
  useLoad(() => dispatch(fetchReasonCodes()));
  const codes = list.data?.find((row) => row.area === area)?.codes ?? [];
  return (
    <ActionDialog
      preview={(_note, code) => {
        const told = codes.find((item) => item.code === code)?.told;
        const reader = area === "cashout_reject" ? "rider" : "customer";
        return told ? (
          <Notice tone="info">
            The {reader} reads: {told}
          </Notice>
        ) : null;
      }}
      {...dialog}
      error={error ?? (list.data ? null : list.error)}
      reason={{
        label: "Note",
        hint: 'Only staff read the reason and the note. "Other" needs a note.',
        limit: 500,
        codes,
      }}
      onConfirm={(note, reasonCode) => onConfirm({ reasonCode: reasonCode!, note })}
    />
  );
}
