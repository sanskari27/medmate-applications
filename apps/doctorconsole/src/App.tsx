import { useState } from "react";
import {
  ACCOUNT_TYPE,
  clearSession,
  homePath,
  postJson,
  readSession,
  roleLabel,
  roleMismatch,
  writeSession,
  type Account,
  type ClinicRole,
  type OtpPurpose,
  type Session,
} from "./auth";

type Phase = "intro" | "login" | "signup" | "pin" | "home";

export function App() {
  const existing = readSession();
  const [phase, setPhase] = useState<Phase>(
    existing
      ? homePath(existing.account, false) === "/pin"
        ? "pin"
        : "home"
      : "intro",
  );
  const [session, setSession] = useState<Session | null>(existing);
  const [role, setRole] = useState<ClinicRole>("owner");
  const [mode, setMode] = useState<"login" | "signup">("login");
  const [phone, setPhone] = useState("");
  const [otp, setOtp] = useState("");
  const [pin, setPin] = useState("");
  const [again, setAgain] = useState("");
  const [otpSent, setOtpSent] = useState(false);
  const [pinMode, setPinMode] = useState(false);
  const [resetPin, setResetPin] = useState(false);
  const [fault, setFault] = useState<string | null>(null);

  function openSession(next: Session, pinReset: boolean) {
    writeSession(next);
    setSession(next);
    setPhase(homePath(next.account, pinReset) === "/pin" ? "pin" : "home");
  }

  async function sendCode(purpose: OtpPurpose) {
    if (!/^\d{10}$/.test(phone)) {
      setFault("Enter a 10-digit mobile number");
      return;
    }
    setFault(null);
    try {
      const sent = await postJson<{ mode: "otp" | "pin" }>("/auth/otp/send", {
        phone,
        accountType: ACCOUNT_TYPE,
        purpose,
      });
      if (sent.mode === "pin") {
        if (purpose === "signup") {
          setFault(
            "This number is a clinic owner. Choose Clinic owner to sign in.",
          );
          return;
        }
        setPinMode(true);
        setOtpSent(false);
        setPin("");
        return;
      }
      setOtpSent(true);
      setPinMode(false);
      setResetPin(purpose === "pin_reset");
      setOtp("");
    } catch (error) {
      setFault(error instanceof Error ? error.message : "Could not send OTP");
    }
  }

  async function verify() {
    const expected: ClinicRole = mode === "signup" ? "owner" : role;
    try {
      if (pinMode && !otpSent) {
        if (!/^\d{4}$/.test(pin)) return;
        const next = await postJson<Session>("/auth/pin", {
          phone,
          accountType: ACCOUNT_TYPE,
          pin,
        });
        const mismatch = roleMismatch(next.account, expected);
        if (mismatch) {
          await postJson("/auth/sign-out", {
            refreshToken: next.refreshToken,
          }).catch(() => undefined);
          setFault(mismatch);
          return;
        }
        openSession(next, false);
        return;
      }
      if (!/^\d{6}$/.test(otp)) return;
      const purpose: OtpPurpose = resetPin
        ? "pin_reset"
        : mode === "signup"
          ? "signup"
          : "login";
      const next = await postJson<Session>("/auth/otp/verify", {
        phone,
        accountType: ACCOUNT_TYPE,
        purpose,
        code: otp,
      });
      const mismatch = roleMismatch(next.account, expected);
      if (mismatch) {
        await postJson("/auth/sign-out", {
          refreshToken: next.refreshToken,
        }).catch(() => undefined);
        setFault(mismatch);
        return;
      }
      openSession(next, purpose === "pin_reset");
    } catch (error) {
      setFault(error instanceof Error ? error.message : "Could not sign in");
    }
  }

  async function savePin() {
    if (!/^\d{4}$/.test(pin) || pin !== again || !session) {
      setFault(pin !== again ? "PINs do not match" : "Enter the 4-digit PIN");
      return;
    }
    try {
      const account = await postJson<Account>(
        "/auth/pin/set",
        { pin },
        session.accessToken,
      );
      const next = { ...session, account };
      writeSession(next);
      setSession(next);
      setPhase("home");
      setFault(null);
    } catch (error) {
      setFault(error instanceof Error ? error.message : "Could not save PIN");
    }
  }

  async function signOut() {
    if (session) {
      await postJson("/auth/sign-out", {
        refreshToken: session.refreshToken,
      }).catch(() => undefined);
    }
    clearSession();
    setSession(null);
    setPhase("intro");
    setOtpSent(false);
    setPinMode(false);
    setFault(null);
  }

  if (phase === "pin") {
    return (
      <main className="card">
        <h1>Create your login PIN</h1>
        <p>
          Use this 4-digit PIN next time. A code is only sent for signup or if
          you forget the PIN.
        </p>
        <label>
          4-digit PIN
          <input
            value={pin}
            inputMode="numeric"
            maxLength={4}
            type="password"
            onChange={(event) => setPin(event.target.value.replace(/\D/g, ""))}
          />
        </label>
        <label>
          Confirm PIN
          <input
            value={again}
            inputMode="numeric"
            maxLength={4}
            type="password"
            onChange={(event) =>
              setAgain(event.target.value.replace(/\D/g, ""))
            }
          />
        </label>
        {fault ? <p className="fault">{fault}</p> : null}
        <button type="button" onClick={() => void savePin()}>
          Save PIN
        </button>
      </main>
    );
  }

  if (phase === "home") {
    return (
      <main className="card">
        <p className="brand">Doctor Console</p>
        <h1>Clinic home</h1>
        <p>
          Signed in as {session?.account.displayName || session?.account.phone}{" "}
          · {roleLabel(session?.account.clinicRole)}
        </p>
        <p>The clinic dashboard will be added here.</p>
        <button type="button" onClick={() => void signOut()}>
          Sign out
        </button>
      </main>
    );
  }

  if (phase === "intro") {
    return (
      <main className="card">
        <p className="brand">Namma MedMate · Doctor Console</p>
        <h1>Run your clinic from one screen.</h1>
        <p>
          Appointments, patients, and the clinic day — this console is for
          doctors and clinic owners.
        </p>
        <button
          type="button"
          onClick={() => {
            setMode("signup");
            setPhase("signup");
            setFault(null);
          }}
        >
          Get started
        </button>
        <button
          type="button"
          className="link"
          onClick={() => {
            setMode("login");
            setPhase("login");
            setFault(null);
          }}
        >
          I already have an account · Log in
        </button>
      </main>
    );
  }

  const heading = otpSent
    ? "Enter the OTP"
    : pinMode
      ? "Enter your PIN"
      : mode === "signup"
        ? "Create your clinic"
        : "Log in to continue";

  return (
    <main className="card">
      <h1>{heading}</h1>
      <p>
        {otpSent
          ? `We sent a 6-digit code to ${phone}.`
          : "Your clinic, on one screen."}
      </p>
      {!otpSent && !pinMode && mode === "login" ? (
        <div className="roles" role="radiogroup" aria-label="Account">
          <button
            type="button"
            aria-checked={role === "owner"}
            onClick={() => setRole("owner")}
          >
            Clinic owner
          </button>
          <button
            type="button"
            aria-checked={role === "staff"}
            onClick={() => setRole("staff")}
          >
            Staff
          </button>
        </div>
      ) : null}
      {!otpSent && !pinMode ? (
        <label>
          Mobile number
          <input
            value={phone}
            inputMode="numeric"
            maxLength={10}
            placeholder="9886012345"
            onChange={(event) =>
              setPhone(event.target.value.replace(/\D/g, ""))
            }
          />
        </label>
      ) : null}
      {pinMode && !otpSent ? (
        <label>
          4-digit PIN
          <input
            value={pin}
            inputMode="numeric"
            maxLength={4}
            type="password"
            onChange={(event) => setPin(event.target.value.replace(/\D/g, ""))}
          />
        </label>
      ) : null}
      {otpSent ? (
        <label>
          6-digit OTP
          <input
            value={otp}
            inputMode="numeric"
            maxLength={6}
            onChange={(event) => setOtp(event.target.value.replace(/\D/g, ""))}
          />
        </label>
      ) : null}
      {fault ? <p className="fault">{fault}</p> : null}
      {!otpSent && !pinMode ? (
        <button
          type="button"
          onClick={() => void sendCode(mode === "signup" ? "signup" : "login")}
        >
          Continue
        </button>
      ) : (
        <button type="button" onClick={() => void verify()}>
          {mode === "signup" && !pinMode ? "Verify & continue" : "Log in"}
        </button>
      )}
      {pinMode && !otpSent ? (
        <button
          type="button"
          className="link"
          onClick={() => void sendCode("pin_reset")}
        >
          Forgot PIN
        </button>
      ) : null}
      <button
        type="button"
        className="link"
        onClick={() => {
          setPhase("intro");
          setOtpSent(false);
          setPinMode(false);
          setFault(null);
        }}
      >
        Back
      </button>
    </main>
  );
}
