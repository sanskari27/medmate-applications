import { cva, type VariantProps } from "class-variance-authority";
import type { ComponentProps, ReactNode } from "react";
import { cn } from "../cn";
import { Label } from "../Label";
import { Stack } from "../Stack";
import { Text } from "../Text";

const fieldVariants = cva("", {
  variants: {
    gap: {
      tight: "gap-1",
      normal: "gap-1.5",
    },
  },
  defaultVariants: {
    gap: "normal",
  },
});

export type FieldProps = Omit<ComponentProps<typeof Stack>, "children" | "gap"> &
  VariantProps<typeof fieldVariants> & {
    label: ReactNode;
    htmlFor?: string;
    hint?: string;
    error?: string;
    children: ReactNode;
  };

export function Field({
  className,
  label,
  htmlFor,
  hint,
  error,
  children,
  gap,
  ...props
}: FieldProps) {
  return (
    <Stack data-slot="field" className={cn(fieldVariants({ gap }), className)} {...props}>
      <Label htmlFor={htmlFor}>{label}</Label>
      {children}
      {error ? (
        <Text role="alert" className="text-[12px] font-bold text-rose">
          {error}
        </Text>
      ) : null}
      {hint && !error ? <Text variant="caption">{hint}</Text> : null}
    </Stack>
  );
}
