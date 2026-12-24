import { QUEUE_REFRESH, useLoad } from "@/libs/hooks/useLoad";
import type { QueueKey } from "@/libs/types/queues";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { fetchQueueCount } from "./queuesThunks";

/** The number of open items per queue, refreshed every 30 seconds. */
export function useQueueCounts(queues: QueueKey[]) {
  const dispatch = useAppDispatch();
  useLoad(
    () => queues.forEach((queue) => void dispatch(fetchQueueCount(queue))),
    queues,
    QUEUE_REFRESH,
  );
  return useAppSelector((state) => state.queues);
}
