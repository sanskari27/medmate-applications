import { useRef } from "react";
import { cn } from "../cn";
import { placeDigits } from "../placeDigits";

export function OtpInput({
  length,
  value,
  onChange,
  label,
  masked = false,
  id,
  invalid = false,
  autoFocus = false,
}: {
  length: number;
  value: string;
  onChange: (next: string) => void;
  label: string;
  masked?: boolean;
  id?: string;
  invalid?: boolean;
  autoFocus?: boolean;
}) {
  const boxes = useRef<Array<HTMLInputElement | null>>([]);

  function write(index: number, raw: string) {
    const next = placeDigits(value, length, index, raw);
    onChange(next.value);
    boxes.current[next.focus]?.focus();
  }

  return (
    <div
      className="grid w-full gap-2"
      style={{ gridTemplateColumns: `repeat(${length}, minmax(0, 1fr))` }}
      role="group"
      aria-label={label}
      data-slot="otp-input"
    >
      {Array.from({ length }, (_, index) => (
        <input
          key={index}
          id={index === 0 ? id : undefined}
          ref={(node) => {
            boxes.current[index] = node;
          }}
          value={value[index] ?? ""}
          inputMode="numeric"
          autoComplete={masked ? "off" : index === 0 ? "one-time-code" : "off"}
          aria-label={`${label}, digit ${index + 1} of ${length}`}
          aria-invalid={invalid || undefined}
          maxLength={index === 0 ? length : 1}
          // password inputs draw the disc off-center; text-security keeps OTP metrics
          type="text"
          autoFocus={autoFocus && index === 0}
          className={cn(
            "h-12 w-full min-w-0 rounded-sm border border-line-2 bg-paper px-0 text-center font-mono text-[22px] leading-[46px] font-extrabold text-ink tabular-nums outline-none transition-[border-color,box-shadow] duration-[140ms]",
            "hover:border-[#b9d0c2] focus:border-mid focus:shadow-focus",
            masked && "[-webkit-text-security:disc]",
            invalid && "border-rose shadow-[0_0_0_3px_rgba(220,38,38,0.15)]",
          )}
          onChange={(event) => write(index, event.target.value)}
          onKeyDown={(event) => {
            if (event.key === "Backspace" && !value[index] && index > 0) {
              event.preventDefault();
              write(index - 1, "");
            }
          }}
          onPaste={(event) => {
            event.preventDefault();
            write(0, event.clipboardData.getData("text"));
          }}
        />
      ))}
    </div>
  );
}
