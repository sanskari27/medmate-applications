import { cva, type VariantProps } from "class-variance-authority";
import type { ComponentProps } from "react";
import { cn } from "../cn";

const inputVariants = cva(
  "w-full text-sm leading-[normal] text-ink outline-none transition-[border-color,box-shadow] duration-[140ms] placeholder:text-faint",
  {
    variants: {
      variant: {
        default:
          "rounded-sm border border-line-2 bg-paper px-3 py-[9px] hover:border-[#b9d0c2] focus:border-mid focus:shadow-focus max-[767px]:text-base",
        plain: "border-0 bg-transparent px-0 py-2 shadow-none focus:shadow-none",
      },
      controlSize: {
        sm: "py-1.5 text-xs",
        md: "",
        lg: "py-3 text-sm",
      },
    },
    defaultVariants: {
      variant: "default",
      controlSize: "md",
    },
  },
);

export type InputProps = Omit<ComponentProps<"input">, "size"> & VariantProps<typeof inputVariants>;

export function Input({ className, variant, controlSize, ...props }: InputProps) {
  return (
    <input
      data-slot="input"
      className={cn(inputVariants({ variant, controlSize }), className)}
      {...props}
    />
  );
}

export { inputVariants };
