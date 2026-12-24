import { RecordLink } from "@/components/molecules/RecordLink";
import { useCan } from "@/store/slices/auth";

/** For an admin or the person who asked. Nobody else can open a request, so others see nothing. */
export function RequestLink({ id, own = false }: { id: string; own?: boolean }) {
  const admin = useCan()("approvals:act");
  return admin || own ? <RecordLink to={`/approvals/${id}`}>Open request</RecordLink> : null;
}
