# One login for the partner console

**Why:** people had to choose between Get started and Log in, and then between Owner and Staff, although the server already knows the answer from the number.

## Approaches
1. The console catches the "no account" error and asks for a signup code itself: no server change, but the decision stays in the browser.
2. **Approved by the owner (2026-12-25): the server decides.** The console sends the number and follows the `mode` in the answer.

## Design
- The intro has one button, Get started. The Log in link, the role tabs and the role mismatch errors are gone.
- `POST /auth/otp/send` with `accountType: pharmacy` and `purpose: login` answers `pin`, `otp` or `signup`. For `signup`, the code was sent for a new pharmacy and is verified with `purpose: signup`.
- After sign-in, the account decides the next page: setup, application status, PIN setup or dashboard.
- Blocked staff still have an account, so they are refused and never reach registration.
- For a new number, the OTP step says that verifying registers a pharmacy, and that staff must ask the owner to add them first.
- A refused Forgot PIN is shown on the PIN step, and tells staff to ask their owner.

## Constraints
- A number is either an owner or a member of staff, never both. The unique key on phone and account type enforces it.
- Somebody who registers before the owner adds them becomes an owner, and that number cannot be added as staff.
- Deploy the server before the console.

## Not included
Admin portal login, customer and rider apps, freeing a number that registered by mistake.
