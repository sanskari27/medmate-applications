import type { ReactNode } from "react";
import { Heading } from "@medmate/ui";
import { cn } from "@/libs/utils/className";
import { DialogClose, useModalDialog } from "@/libs/hooks/useDialog";

const dialogClass =
  "m-auto max-h-[min(92dvh,760px)] overflow-auto overscroll-contain rounded-lg border-0 bg-paper p-0 text-ink shadow-pop backdrop:overflow-hidden backdrop:bg-[rgba(13,32,21,0.5)] backdrop:overscroll-contain";

const widths = {
  narrow: "w-[min(520px,calc(100%-2rem))]",
  wide: "w-[min(720px,calc(100%-2rem))]",
} as const;

/** A press outside does not close it, because typed text would be lost. */
export function ModalDialog({
  title,
  titleId,
  onClose,
  width = "narrow",
  describedBy,
  locked,
  children,
}: {
  title: string;
  titleId: string;
  onClose: () => void;
  width?: keyof typeof widths;
  /** The id of the text that says what will happen. It is read out with the title. */
  describedBy?: string;
  /** True while a request runs: nothing closes the dialog. */
  locked?: boolean;
  children: ReactNode;
}) {
  const dialogRef = useModalDialog(onClose, locked);
  function close() {
    const dialog = dialogRef.current;
    if (!dialog || typeof dialog.close !== "function") {
      onClose();
      return;
    }
    dialog.close();
    if (dialog.open) onClose();
  }
  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      aria-describedby={describedBy}
      className={cn(dialogClass, widths[width])}
    >
      <DialogClose.Provider value={close}>
        <div className="grid gap-4 px-5 py-5">
          <Heading id={titleId} level={2} className="text-[17px]">
            {title}
          </Heading>
          {children}
        </div>
      </DialogClose.Provider>
    </dialog>
  );
}
