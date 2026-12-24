import type { ChannelHealth, MessagePage, MessageSearch } from "@/libs/types/messages";
import { request } from "@/services/api";

export const messagesService = {
  /** A search with a body, so that no address or server log holds a phone number. */
  search(body: MessageSearch) {
    return request<MessagePage>("/api/v1/admin/messages/search", { method: "POST", body });
  },
  channels() {
    return request<ChannelHealth[]>("/api/v1/admin/channels");
  },
};
