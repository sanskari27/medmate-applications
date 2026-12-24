import { messagesService } from "@/services/messages";
import { loadThunk } from "@/store/loadThunk";

export const fetchChannels = loadThunk(
  "messages/channels",
  (_: void) => messagesService.channels(),
  "Could not load the channels",
);
