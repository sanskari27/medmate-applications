import logo from "@/assets/medmate-logo.png";
import logoLight from "@/assets/medmate-logo-light.png";
import { cn } from "@/libs/utils/className";

const ALT = "MedMate Partner Console";

export function BrandLogo({
  className,
  compact = false,
  onLight = false,
}: {
  className?: string;
  compact?: boolean;
  onLight?: boolean;
}) {
  if (compact) {
    // shortcut: crop matches the current PNG letter bounds, recrop if the asset changes
    return (
      <span
        role="img"
        aria-label={ALT}
        className={cn("relative block h-10 w-10 shrink-0 overflow-hidden", className)}
      >
        <img
          src={logo}
          alt=""
          className="absolute top-[-32%] left-[-32%] h-auto w-[662%] max-w-none"
        />
      </span>
    );
  }
  return (
    <img
      src={onLight ? logoLight : logo}
      alt={ALT}
      className={cn("h-12 w-auto max-w-full self-start object-contain object-left", className)}
    />
  );
}
