import type { ReactNode } from "react";
import { Box } from "@/components/ui/Box";
import { cn } from "@/utils/className";

export function Modal({
  label,
  children,
  onClose,
  className,
  panelClassName,
  closeOnBackdrop = false,
}: {
  label: string;
  children: ReactNode;
  onClose: () => void;
  className?: string;
  panelClassName?: string;
  closeOnBackdrop?: boolean;
}) {
  return (
    <Box
      className={cn(
        "fixed inset-0 z-[100] flex items-center justify-center bg-deep/50 p-6 backdrop-blur-[3px] max-[767px]:items-end max-[767px]:p-0",
        className,
      )}
      onClick={closeOnBackdrop ? onClose : undefined}
    >
      <Box
        role="dialog"
        aria-modal="true"
        aria-label={label}
        onClick={(event) => event.stopPropagation()}
        className={cn(
          "flex max-h-[90vh] w-full max-w-[480px] flex-col overflow-hidden rounded-lg bg-paper shadow-pop max-[767px]:max-h-[92dvh] max-[767px]:max-w-none max-[767px]:rounded-t-2xl max-[767px]:rounded-b-none",
          panelClassName,
        )}
      >
        {children}
      </Box>
    </Box>
  );
}
