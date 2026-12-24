import { Button } from "@medmate/ui";
import { SECTIONS, type SectionId } from "@/screens/profile/model/options";

export function SectionMenu({ problemIn }: { problemIn: SectionId | null }) {
  function jump(id: SectionId) {
    const section = document.getElementById(id)!;
    section.scrollIntoView();
    section.focus({ preventScroll: true });
  }
  return (
    <nav
      aria-label="Profile sections"
      className="sticky -top-3.5 z-10 min-w-0 overflow-x-auto bg-canvas py-2 [scrollbar-width:none] min-[768px]:-top-[18px] min-[1100px]:-top-[22px] min-[1280px]:top-0 min-[1280px]:w-[190px] min-[1280px]:shrink-0 min-[1280px]:self-start min-[1280px]:py-0"
    >
      <ul className="m-0 flex list-none gap-2 p-0 min-[1280px]:flex-col min-[1280px]:gap-1">
        {SECTIONS.map((section) => (
          <li key={section.id} className="shrink-0">
            <Button
              type="button"
              variant="ghost"
              onClick={() => jump(section.id)}
              className="rounded-full focus-visible:border-mid focus-visible:shadow-none max-[767px]:h-11 min-[1280px]:w-full min-[1280px]:justify-between min-[1280px]:rounded-sm min-[1280px]:border-transparent min-[1280px]:bg-transparent min-[1280px]:hover:bg-wash"
            >
              {section.label}
              {problemIn === section.id ? (
                <span className="h-2 w-2 shrink-0 rounded-full bg-rose">
                  <span className="sr-only">Needs fixing</span>
                </span>
              ) : null}
            </Button>
          </li>
        ))}
      </ul>
    </nav>
  );
}
