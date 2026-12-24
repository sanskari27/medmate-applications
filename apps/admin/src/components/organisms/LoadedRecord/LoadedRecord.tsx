import type { ComponentProps } from "react";
import { Loaded } from "@/components/molecules/PageStates";
import { RecordPage } from "../RecordPage";

/**
 * `Loaded` for a record page. While the record loads, or when it cannot be loaded, the page has
 * its title and its way back. The child renders its own `RecordPage` with the same `back`.
 */
export function LoadedRecord<T>({
  title,
  back,
  ...state
}: Omit<ComponentProps<typeof Loaded<T>>, "frame" | "keep"> & {
  /** What the record is, because its name is not known yet. For example "Order". */
  title: string;
  back: ComponentProps<typeof RecordPage>["back"];
}) {
  return (
    <Loaded
      {...state}
      frame={(part) => (
        <RecordPage title={title} back={back} waiting>
          <div className="rounded-md border border-line bg-paper">{part}</div>
        </RecordPage>
      )}
    />
  );
}
