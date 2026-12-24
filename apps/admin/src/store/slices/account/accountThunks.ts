import { accountService } from "@/services/account";
import { loadThunk } from "@/store/loadThunk";

export const fetchAlertEmail = loadThunk(
  "account/fetchEmail",
  (_: void) => accountService.email(),
  "Could not load your email address",
);
export const sendEmailCode = loadThunk(
  "account/sendCode",
  accountService.sendCode,
  "Could not send the code",
);
export const confirmEmail = loadThunk(
  "account/confirmEmail",
  accountService.confirm,
  "Could not confirm the address",
);
export const fetchRecoveryStatus = loadThunk(
  "account/fetchRecovery",
  (_: void) => accountService.recoveryStatus(),
  "Could not load your recovery codes",
);
