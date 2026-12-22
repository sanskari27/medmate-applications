import { useEffect } from "react";
import { useRegisterQuery } from "@/libs/hooks/useRegisterQuery";
import { dateRange, resolveDateFilter, type DatePreset } from "@/libs/utils/dateRange";

export function useDateFilter(today: string) {
  const register = useRegisterQuery();
  const resolved = resolveDateFilter(register.get("preset"), register.from, register.to, today);

  useEffect(() => {
    if (register.from || register.to || register.get("preset")) return;
    const next = dateRange("this-month", today);
    register.setQuery({ preset: "this-month", from: next.from, to: next.to });
  }, [register, register.from, register.to, today]);

  function choose(preset: DatePreset, from = "", to = "") {
    if (preset === "custom") {
      register.setQuery({
        preset: "custom",
        from: from || null,
        to: to || null,
      });
      return;
    }
    const next = dateRange(preset, today);
    register.setQuery({ preset, from: next.from, to: next.to });
  }

  return { ...resolved, choose };
}
