import logoLight from "@/assets/medmate-logo-light.png";
import logoIcon from "@/assets/medmate-logo-small.png";
import logo from "@/assets/medmate-logo.png";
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
    return <img src={logoIcon} alt={ALT} className={cn("h-10 w-10", className)} />;
  }
  return (
    <img
      src={onLight ? logoLight : logo}
      alt={ALT}
      className={cn("h-12 w-auto max-w-full self-start object-contain object-left", className)}
    />
  );
}
