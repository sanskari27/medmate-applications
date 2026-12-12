import { useState, type FormEvent, type ReactNode } from "react";
import {
  Box,
  Button,
  Field,
  Heading,
  Input,
  OtpInput,
  Stack,
  Text,
} from "@medmate/ui";
import {
  clearSession,
  faultText,
  postJson,
  readSession,
  roleLabel,
  writeSession,
  type Account,
  type OtpChallenge,
  type Session,
} from "./auth";

type Phase = "intro" | "signup" | "login" | "code" | "pin" | "home" | "set-pin";

export function App() {
  const existing = readSession();
  const [phase, setPhase] = useState<Phase>(existing ? "home" : "intro");
  const [session, setSession] = useState<Session | null>(existing);
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [otp, setOtp] = useState("");
  const [pin, setPin] = useState("");
  const [again, setAgain] = useState("");
  const [purpose, setPurpose] = useState<"signup" | "login">("login");
  const [pinConfigured, setPinConfigured] = useState(false);
  const [fault, setFault] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  function arrive(next: Session) {
    writeSession(next);
    setSession(next);
    setPin("");
    setAgain("");
    setFault(null);
    setPhase(next.account.pinConfigured ? "home" : "set-pin");
  }

  async function run(task: () => Promise<void>) {
    setPending(true);
    setFault(null);
    try {
      await task();
    } catch (error) {
      setFault(faultText(error));
    } finally {
      setPending(false);
    }
  }

  function requestSignup() {
    if (!name.trim() || !email.trim() || !/^\d{10}$/.test(phone)) {
      setFault("Enter your name, email, and a 10-digit mobile number");
      return;
    }
    void run(async () => {
      const sent = await postJson<OtpChallenge>(
        "/auth/signup/otp",
        { displayName: name.trim(), email: email.trim(), phone },
        null,
      );
      setPurpose("signup");
      setPinConfigured(sent.value.pinConfigured);
      setOtp("");
      setPhase("code");
    });
  }

  function requestLogin() {
    if (!/^\d{10}$/.test(phone)) {
      setFault("Enter a 10-digit mobile number");
      return;
    }
    void run(async () => {
      const sent = await postJson<OtpChallenge>(
        "/auth/login/otp",
        { phone },
        null,
      );
      setPurpose("login");
      setPinConfigured(sent.value.pinConfigured);
      setOtp("");
      setPhase("code");
    });
  }

  function sendSignup(event: FormEvent) {
    event.preventDefault();
    requestSignup();
  }

  function sendLogin(event: FormEvent) {
    event.preventDefault();
    requestLogin();
  }

  function verify(event: FormEvent) {
    event.preventDefault();
    if (!/^\d{6}$/.test(otp)) {
      setFault("Enter the 6-digit code");
      return;
    }
    void run(async () => {
      const path =
        purpose === "signup" ? "/auth/signup/verify" : "/auth/login/verify";
      const next = await postJson<Session>(path, { phone, code: otp }, null);
      arrive(next.value);
    });
  }

  function loginWithPin(event: FormEvent) {
    event.preventDefault();
    if (!/^\d{4}$/.test(pin)) {
      setFault("Enter the 4-digit PIN");
      return;
    }
    void run(async () => {
      const next = await postJson<Session>(
        "/auth/login/pin",
        { phone, pin },
        null,
      );
      arrive(next.value);
    });
  }

  function savePin(event: FormEvent) {
    event.preventDefault();
    if (!session || !/^\d{4}$/.test(pin) || pin !== again) {
      setFault(
        pin !== again ? "The two PINs do not match" : "Enter a 4-digit PIN",
      );
      return;
    }
    void run(async () => {
      const saved = await postJson<Account>("/auth/pin", { pin }, session);
      const next = { ...(saved.session ?? session), account: saved.value };
      writeSession(next);
      setSession(next);
      setPhase("home");
    });
  }

  async function signOut() {
    if (session) {
      await postJson(
        "/auth/sign-out",
        { refreshToken: session.refreshToken },
        null,
      ).catch(() => undefined);
    }
    clearSession();
    setSession(null);
    setPhase("intro");
    setFault(null);
  }

  if (phase === "home" && session) {
    return (
      <Home
        session={session}
        onPin={() => {
          setPin("");
          setAgain("");
          setFault(null);
          setPhase("set-pin");
        }}
        onSignOut={() => void signOut()}
      />
    );
  }

  if (phase === "set-pin") {
    return (
      <Center>
        <Heading level={2} className="text-[24px]">
          Create your login PIN
        </Heading>
        <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">
          A 4-digit PIN is a faster return. It does not turn off the text code.
          You can skip this.
        </Text>
        <form onSubmit={savePin}>
          <Field label="4-digit PIN">
            <OtpInput
              length={4}
              value={pin}
              onChange={setPin}
              label="New PIN"
              masked
              autoFocus
            />
          </Field>
          <Field
            className="mt-3"
            label="Confirm PIN"
            error={fault ?? undefined}
          >
            <OtpInput
              length={4}
              value={again}
              onChange={setAgain}
              label="Confirm PIN"
              masked
            />
          </Field>
          <Button
            size="lg"
            block
            className="mt-[22px]"
            type="submit"
            disabled={pending}
          >
            {pending ? "Saving…" : "Save PIN"}
          </Button>
        </form>
        <Button
          variant="link"
          className="mt-3.5 block w-full text-center text-[13px]"
          onClick={() => {
            setFault(null);
            setPhase("home");
          }}
        >
          Skip for now
        </Button>
      </Center>
    );
  }

  return (
    <AuthFrame>
      <Stack className="animate-[pd-ob-in_0.25s_ease] motion-reduce:animate-none">
        {phase === "intro" ? (
          <Stack align="center" className="text-center">
            <Heading
              level={2}
              className="max-w-[360px] font-display text-[1.375rem]"
            >
              The clinic, on one screen.
            </Heading>
            <Text
              variant="muted"
              className="mt-3 max-w-[380px] text-[14px] leading-normal"
            >
              Register the practice, or come back with a code. A PIN is
              optional, and a text still works after you set one.
            </Text>
            <Button
              size="lg"
              block
              className="mt-[22px]"
              onClick={() => {
                setFault(null);
                setPhase("signup");
              }}
            >
              Open a practice <Arrow />
            </Button>
            <Button
              variant="link"
              className="mt-3.5 block w-full text-[13px]"
              onClick={() => {
                setFault(null);
                setPhase("login");
              }}
            >
              I already work here · Log in
            </Button>
          </Stack>
        ) : null}

        {phase === "signup" || phase === "login" ? (
          <form onSubmit={phase === "signup" ? sendSignup : sendLogin}>
            <Heading level={2} className="font-display text-[1.5rem]">
              {phase === "signup" ? "Create your clinic" : "Log in to continue"}
            </Heading>
            <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">
              {phase === "signup"
                ? "Your name, email, and mobile. We send a code."
                : "We text a code. If you already chose a PIN, you can use that instead."}
            </Text>
            {phase === "signup" ? (
              <Stack className="mb-3 gap-3">
                <Field label="Your name" htmlFor="signup-name">
                  <Input
                    id="signup-name"
                    value={name}
                    autoComplete="name"
                    autoFocus
                    onChange={(event) => setName(event.target.value)}
                  />
                </Field>
                <Field label="Email" htmlFor="signup-email">
                  <Input
                    id="signup-email"
                    type="email"
                    value={email}
                    autoComplete="email"
                    onChange={(event) => setEmail(event.target.value)}
                  />
                </Field>
              </Stack>
            ) : null}
            <Field
              label="Mobile number"
              htmlFor="login-phone"
              error={fault ?? undefined}
            >
              <Stack direction="row" align="stretch" className="gap-2">
                <Text
                  as="span"
                  className="grid place-items-center rounded-sm border border-line-2 bg-wash px-3.5 font-extrabold text-dark"
                >
                  +91
                </Text>
                <Input
                  id="login-phone"
                  className="min-w-0 flex-1"
                  inputMode="numeric"
                  autoComplete="tel"
                  maxLength={10}
                  value={phone}
                  autoFocus={phase === "login"}
                  placeholder="9886012345"
                  aria-invalid={Boolean(fault)}
                  onChange={(event) => {
                    setPhone(event.target.value.replace(/\D/g, ""));
                    setFault(null);
                  }}
                />
              </Stack>
            </Field>
            <Button
              size="lg"
              block
              className="mt-[22px]"
              type="submit"
              disabled={pending || !/^\d{10}$/.test(phone)}
            >
              {pending
                ? "Sending…"
                : phase === "signup"
                  ? "Send my code"
                  : "Text me a code"}{" "}
              <Arrow />
            </Button>
            {phase === "login" ? (
              <Button
                variant="link"
                className="mt-3.5 block w-full text-center text-[13px]"
                onClick={() => {
                  if (!/^\d{10}$/.test(phone)) {
                    setFault("Enter a 10-digit mobile number");
                    return;
                  }
                  setFault(null);
                  setPin("");
                  setPhase("pin");
                }}
              >
                I have a PIN
              </Button>
            ) : null}
            <Back
              onClick={() => {
                setFault(null);
                setPhase("intro");
              }}
            />
          </form>
        ) : null}

        {phase === "code" ? (
          <form onSubmit={verify}>
            <Heading level={2} className="font-display text-[1.5rem]">
              Enter the OTP
            </Heading>
            <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">
              We sent a 6-digit code to +91 {phone}.
            </Text>
            <Field
              label="6-digit OTP"
              htmlFor="login-otp"
              error={fault ?? undefined}
            >
              <OtpInput
                id="login-otp"
                length={6}
                value={otp}
                onChange={(next) => {
                  setOtp(next);
                  setFault(null);
                }}
                label="6-digit code"
                invalid={Boolean(fault)}
                autoFocus
              />
            </Field>
            <Button
              size="lg"
              block
              className="mt-[22px]"
              type="submit"
              disabled={pending || otp.length !== 6}
            >
              {pending
                ? "Checking…"
                : purpose === "signup"
                  ? "Create the practice"
                  : "Enter the clinic"}
            </Button>
            <Button
              variant="link"
              className="mt-3.5 block w-full text-center text-[13px]"
              disabled={pending}
              onClick={() =>
                purpose === "signup" ? requestSignup() : requestLogin()
              }
            >
              Resend code
            </Button>
            {pinConfigured ? (
              <Button
                variant="link"
                className="mt-1 block w-full text-center text-[13px]"
                onClick={() => {
                  setFault(null);
                  setPin("");
                  setPhase("pin");
                }}
              >
                Use PIN instead
              </Button>
            ) : null}
            <Back
              onClick={() => {
                setFault(null);
                setPhase(purpose === "signup" ? "signup" : "login");
              }}
            />
          </form>
        ) : null}

        {phase === "pin" ? (
          <form onSubmit={loginWithPin}>
            <Heading level={2} className="font-display text-[1.5rem]">
              Enter your PIN
            </Heading>
            <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">
              Signing in as +91 {phone}. A code still works whenever you want
              it.
            </Text>
            <Field
              label="4-digit PIN"
              htmlFor="login-pin"
              error={fault ?? undefined}
            >
              <OtpInput
                id="login-pin"
                length={4}
                value={pin}
                onChange={(next) => {
                  setPin(next);
                  setFault(null);
                }}
                label="4-digit PIN"
                masked
                invalid={Boolean(fault)}
                autoFocus
              />
            </Field>
            <Button
              size="lg"
              block
              className="mt-[22px]"
              type="submit"
              disabled={pending || pin.length !== 4}
            >
              {pending ? "Checking…" : "Enter the clinic"}
            </Button>
            <Button
              variant="link"
              className="mt-3.5 block w-full text-center text-[13px]"
              onClick={() => requestLogin()}
            >
              Text me a code instead
            </Button>
            <Back
              onClick={() => {
                setFault(null);
                setPhase("login");
              }}
            />
          </form>
        ) : null}
      </Stack>
    </AuthFrame>
  );
}

function AuthFrame({ children }: { children: ReactNode }) {
  return (
    <Stack direction="row" className="min-h-dvh w-full overflow-auto bg-canvas">
      <Stack className="relative hidden w-[44%] max-w-[560px] shrink-0 flex-col overflow-hidden bg-[linear-gradient(160deg,#1b3d29,#0c2516_70%)] px-11 py-10 text-white min-[861px]:flex">
        <Box
          aria-hidden
          className="pointer-events-none absolute inset-0 bg-[radial-gradient(circle_at_85%_15%,rgba(143,212,168,0.18),transparent_45%),radial-gradient(circle_at_10%_90%,rgba(217,166,72,0.12),transparent_40%)]"
        />
        <Brand />
        <Stack className="relative z-[1] mt-auto">
          <Heading
            level={1}
            className="font-display text-[2rem] [line-height:1.15]! tracking-[-0.02em] text-white"
          >
            Run your clinic
            <br />
            from one screen.
          </Heading>
          <Text className="mt-3.5 max-w-[420px] text-[15px] leading-normal text-white/80">
            Reception, the chair, the lab, and the day’s accounts. One sign-in
            for the practice.
          </Text>
        </Stack>
        <Stack className="relative z-[1] mt-7 gap-2.5">
          <Trust label="OTP, or a 4-digit PIN" />
          <Trust label="Staff roles under one master" />
        </Stack>
        <Text className="relative z-[1] mt-7 text-[11px] leading-normal text-white/45">
          © 2026 Medmate India Technology Private Limited · All rights reserved.
        </Text>
      </Stack>
      <Stack className="grid min-w-0 flex-1 place-items-center p-8 max-[767px]:px-4 max-[767px]:py-5">
        <Stack className="w-full max-w-[440px]">
          <Box className="mb-6 min-[861px]:hidden">
            <Brand compact />
          </Box>
          {children}
        </Stack>
      </Stack>
    </Stack>
  );
}

function Center({ children }: { children: ReactNode }) {
  return (
    <Stack className="grid min-h-dvh w-full place-items-center overflow-auto bg-canvas p-8 max-[767px]:px-4 max-[767px]:py-5">
      <Stack className="w-full max-w-[440px]">{children}</Stack>
    </Stack>
  );
}

function Brand({ compact = false }: { compact?: boolean }) {
  return (
    <Stack direction="row" align="center" gap={3} className="relative z-[1]">
      <Mark />
      <Stack gap={0}>
        <Text
          as="span"
          className={
            compact
              ? "block font-display text-[17px] font-extrabold text-dark"
              : "block font-display text-[17px] font-extrabold text-white"
          }
        >
          <Text as="span" className="text-gold not-italic">
            Namma
          </Text>{" "}
          MedMate
        </Text>
        <Text
          as="span"
          className={
            compact
              ? "text-[9px] font-bold tracking-[0.16em] text-mid uppercase"
              : "text-[9px] font-bold tracking-[0.16em] text-mint uppercase"
          }
        >
          Clinic console
        </Text>
      </Stack>
    </Stack>
  );
}

function Trust({ label }: { label: string }) {
  return (
    <Stack direction="row" align="center" className="gap-2.5">
      <Box className="grid h-7 w-7 place-items-center rounded-sm bg-white/12 text-mint">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" aria-hidden>
          <path
            d="M20 6 9 17l-5-5"
            stroke="currentColor"
            strokeWidth="2.2"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      </Box>
      <Text as="span" className="text-[13.5px] font-semibold text-white/92">
        {label}
      </Text>
    </Stack>
  );
}

function Mark() {
  return (
    <Box className="grid h-11 w-11 shrink-0 place-items-center rounded-md bg-white shadow-[0_8px_22px_#0000004d]">
      <svg width={30} height={30} viewBox="0 0 40 40" fill="none" aria-hidden>
        <path
          d="M20 3.5C12.5 3.5 6.5 9.3 6.5 17c0 8.6 10.7 17.3 12.7 18.8a1.4 1.4 0 0 0 1.6 0C22.8 34.3 33.5 25.6 33.5 17 33.5 9.3 27.5 3.5 20 3.5Z"
          fill="#2F7D52"
        />
        <circle cx="20" cy="16.5" r="8.7" fill="#fff" />
        <path d="M18 10.5h4V14h3.5v4H22v3.5h-4V18h-3.5v-4H18z" fill="#2F7D52" />
        <circle
          cx="27"
          cy="9"
          r="3"
          fill="#D9A648"
          stroke="#fff"
          strokeWidth="1.4"
        />
      </svg>
    </Box>
  );
}

function Arrow() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" aria-hidden>
      <path
        d="M5 12h14M13 6l6 6-6 6"
        stroke="currentColor"
        strokeWidth="2.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}

function Back({ onClick }: { onClick: () => void }) {
  return (
    <Button
      variant="link"
      className="mt-3.5 block w-full text-center text-[13px]"
      onClick={onClick}
    >
      ← Back
    </Button>
  );
}

function Home({
  session,
  onPin,
  onSignOut,
}: {
  session: Session;
  onPin: () => void;
  onSignOut: () => void;
}) {
  const account = session.account;
  return (
    <Stack className="min-h-dvh bg-canvas">
      <Stack
        direction="row"
        align="center"
        justify="between"
        className="border-b border-line bg-paper px-6 py-3"
      >
        <Brand compact />
        <Button variant="ghost" onClick={onSignOut}>
          Sign out
        </Button>
      </Stack>
      <Stack className="mx-auto w-full max-w-3xl gap-4 px-6 py-8">
        <Heading level={1} className="text-[1.75rem]">
          {account.displayName || "Welcome in"}
        </Heading>
        <Text className="text-[13.5px] text-muted">
          {roleLabel(account)} · {account.phone}
        </Text>
        <Stack direction="row" className="mt-2 gap-3 max-[767px]:flex-col">
          <Card title="The chair" body="Consultations open on this desk." />
          <Card
            title="The rooms"
            body="Reception, nursing, lab, and accounts share this sign-in."
          />
        </Stack>
        {account.pinConfigured ? null : (
          <Box className="rounded-lg border border-line bg-wash-2 p-4">
            <Text className="text-[13.5px] text-ink-2">
              No PIN yet. Add one for a faster return, or leave the text code as
              it is.
            </Text>
            <Button variant="secondary" className="mt-3" onClick={onPin}>
              Set a PIN
            </Button>
          </Box>
        )}
      </Stack>
    </Stack>
  );
}

function Card({ title, body }: { title: string; body: string }) {
  return (
    <Box className="min-w-0 flex-1 rounded-lg border border-line bg-paper p-4 shadow-card">
      <Heading level={3} className="text-[15px]">
        {title}
      </Heading>
      <Text className="mt-1 text-[13.5px] text-muted">{body}</Text>
    </Box>
  );
}
