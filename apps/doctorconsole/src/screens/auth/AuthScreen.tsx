import { useState, type FormEvent } from "react";
import { Button, Field, Heading, Input, OtpInput, Stack, Text } from "@medmate/ui";
import { Arrow } from "@/components/atoms/Arrow";
import { Back } from "@/components/atoms/Back";
import { AuthFrame } from "@/components/organisms/AuthFrame";
import { Center } from "@/components/organisms/Center";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import {
  clearErrors,
  loginWithPin as loginWithPinThunk,
  selectSession,
  sendLoginOtp,
  sendSignupOtp,
  setPin as setPinThunk,
  verifyOtp,
} from "@/store/slices/auth";

export type Phase = "intro" | "signup" | "login" | "code" | "pin" | "set-pin" | "home";

export function AuthScreen({ phase, onPhase }: { phase: Phase; onPhase: (phase: Phase) => void }) {
  const dispatch = useAppDispatch();
  const session = useAppSelector(selectSession);
  const sendOtp = useAppSelector((state) => state.auth.sendOtp);
  const verifyState = useAppSelector((state) => state.auth.verify);
  const pinLogin = useAppSelector((state) => state.auth.pinLogin);
  const setPinState = useAppSelector((state) => state.auth.setPin);
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [otp, setOtp] = useState("");
  const [pin, setPin] = useState("");
  const [again, setAgain] = useState("");
  const [purpose, setPurpose] = useState<"signup" | "login">("login");
  const [pinConfigured, setPinConfigured] = useState(false);
  const [fault, setFault] = useState<string | null>(null);

  function fail(message: string) {
    dispatch(clearErrors());
    setFault(message);
  }

  function wipeFault() {
    setFault(null);
    dispatch(clearErrors());
  }

  async function requestSignup() {
    if (!name.trim() || !email.trim() || !/^\d{10}$/.test(phone)) {
      fail("Enter your name, email, and a 10-digit mobile number");
      return;
    }
    setFault(null);
    const result = await dispatch(
      sendSignupOtp({ displayName: name.trim(), email: email.trim(), phone }),
    );
    if (sendSignupOtp.fulfilled.match(result)) {
      setPurpose("signup");
      setPinConfigured(result.payload.pinConfigured);
      setOtp("");
      onPhase("code");
    }
  }

  async function requestLogin() {
    if (!/^\d{10}$/.test(phone)) {
      fail("Enter a 10-digit mobile number");
      return;
    }
    setFault(null);
    const result = await dispatch(sendLoginOtp(phone));
    if (sendLoginOtp.fulfilled.match(result)) {
      setPurpose("login");
      setPinConfigured(result.payload.pinConfigured);
      setOtp("");
      onPhase("code");
    }
  }

  function sendSignup(event: FormEvent) {
    event.preventDefault();
    void requestSignup();
  }

  function sendLogin(event: FormEvent) {
    event.preventDefault();
    void requestLogin();
  }

  async function verify(event: FormEvent) {
    event.preventDefault();
    if (!/^\d{6}$/.test(otp)) {
      fail("Enter the 6-digit code");
      return;
    }
    setFault(null);
    const result = await dispatch(verifyOtp({ phone, code: otp, purpose }));
    if (verifyOtp.fulfilled.match(result)) {
      setPin("");
      setAgain("");
      onPhase(result.payload.account.pinConfigured ? "home" : "set-pin");
    }
  }

  async function loginWithPin(event: FormEvent) {
    event.preventDefault();
    if (!/^\d{4}$/.test(pin)) {
      fail("Enter the 4-digit PIN");
      return;
    }
    setFault(null);
    const result = await dispatch(loginWithPinThunk({ phone, pin }));
    if (loginWithPinThunk.fulfilled.match(result)) {
      setPin("");
      setAgain("");
      onPhase(result.payload.account.pinConfigured ? "home" : "set-pin");
    }
  }

  async function savePin(event: FormEvent) {
    event.preventDefault();
    if (!session || !/^\d{4}$/.test(pin) || pin !== again) {
      fail(pin !== again ? "The two PINs do not match" : "Enter a 4-digit PIN");
      return;
    }
    setFault(null);
    const result = await dispatch(setPinThunk(pin));
    if (setPinThunk.fulfilled.match(result)) onPhase("home");
  }

  const phoneFault = fault ?? sendOtp.error ?? undefined;
  const codeFault = fault ?? verifyState.error ?? undefined;
  const pinFault = fault ?? pinLogin.error ?? undefined;
  const setPinFault = fault ?? setPinState.error ?? undefined;
  const sending = sendOtp.status === "loading";
  const checkingCode = verifyState.status === "loading";
  const checkingPin = pinLogin.status === "loading";
  const savingPin = setPinState.status === "loading";

  if (phase === "set-pin") {
    return (
      <Center>
        <Heading level={2} className="text-[24px]">
          Create your login PIN
        </Heading>
        <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">
          A 4-digit PIN is a faster return. It does not turn off the text code. You can skip this.
        </Text>
        <form onSubmit={(event) => void savePin(event)}>
          <Field label="4-digit PIN">
            <OtpInput length={4} value={pin} onChange={setPin} label="New PIN" masked autoFocus />
          </Field>
          <Field className="mt-3" label="Confirm PIN" error={setPinFault}>
            <OtpInput length={4} value={again} onChange={setAgain} label="Confirm PIN" masked />
          </Field>
          <Button size="lg" block className="mt-[22px]" type="submit" disabled={savingPin}>
            {savingPin ? "Saving…" : "Save PIN"}
          </Button>
        </form>
        <Button
          variant="link"
          className="mt-3.5 block w-full text-center text-[13px]"
          onClick={() => {
            wipeFault();
            onPhase("home");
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
            <Heading level={2} className="max-w-[360px] font-display text-[1.375rem]">
              The clinic, on one screen.
            </Heading>
            <Text variant="muted" className="mt-3 max-w-[380px] text-[14px] leading-normal">
              Register the practice, or come back with a code. A PIN is optional, and a text still
              works after you set one.
            </Text>
            <Button
              size="lg"
              block
              className="mt-[22px]"
              onClick={() => {
                wipeFault();
                onPhase("signup");
              }}
            >
              Open a practice <Arrow />
            </Button>
            <Button
              variant="link"
              className="mt-3.5 block w-full text-[13px]"
              onClick={() => {
                wipeFault();
                onPhase("login");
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
            <Field label="Mobile number" htmlFor="login-phone" error={phoneFault}>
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
                  aria-invalid={Boolean(phoneFault)}
                  onChange={(event) => {
                    setPhone(event.target.value.replace(/\D/g, ""));
                    wipeFault();
                  }}
                />
              </Stack>
            </Field>
            <Button
              size="lg"
              block
              className="mt-[22px]"
              type="submit"
              disabled={sending || !/^\d{10}$/.test(phone)}
            >
              {sending ? "Sending…" : phase === "signup" ? "Send my code" : "Text me a code"}{" "}
              <Arrow />
            </Button>
            {phase === "login" ? (
              <Button
                variant="link"
                className="mt-3.5 block w-full text-center text-[13px]"
                onClick={() => {
                  if (!/^\d{10}$/.test(phone)) {
                    fail("Enter a 10-digit mobile number");
                    return;
                  }
                  wipeFault();
                  setPin("");
                  onPhase("pin");
                }}
              >
                I have a PIN
              </Button>
            ) : null}
            <Back
              onClick={() => {
                wipeFault();
                onPhase("intro");
              }}
            />
          </form>
        ) : null}

        {phase === "code" ? (
          <form onSubmit={(event) => void verify(event)}>
            <Heading level={2} className="font-display text-[1.5rem]">
              Enter the OTP
            </Heading>
            <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">
              We sent a 6-digit code to +91 {phone}.
            </Text>
            <Field label="6-digit OTP" htmlFor="login-otp" error={codeFault}>
              <OtpInput
                id="login-otp"
                length={6}
                value={otp}
                onChange={(next) => {
                  setOtp(next);
                  wipeFault();
                }}
                label="6-digit code"
                invalid={Boolean(codeFault)}
                autoFocus
              />
            </Field>
            <Button
              size="lg"
              block
              className="mt-[22px]"
              type="submit"
              disabled={checkingCode || otp.length !== 6}
            >
              {checkingCode
                ? "Checking…"
                : purpose === "signup"
                  ? "Create the practice"
                  : "Enter the clinic"}
            </Button>
            <Button
              variant="link"
              className="mt-3.5 block w-full text-center text-[13px]"
              disabled={sending || checkingCode}
              onClick={() => void (purpose === "signup" ? requestSignup() : requestLogin())}
            >
              Resend code
            </Button>
            {pinConfigured ? (
              <Button
                variant="link"
                className="mt-1 block w-full text-center text-[13px]"
                onClick={() => {
                  wipeFault();
                  setPin("");
                  onPhase("pin");
                }}
              >
                Use PIN instead
              </Button>
            ) : null}
            <Back
              onClick={() => {
                wipeFault();
                onPhase(purpose === "signup" ? "signup" : "login");
              }}
            />
          </form>
        ) : null}

        {phase === "pin" ? (
          <form onSubmit={(event) => void loginWithPin(event)}>
            <Heading level={2} className="font-display text-[1.5rem]">
              Enter your PIN
            </Heading>
            <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">
              Signing in as +91 {phone}. A code still works whenever you want it.
            </Text>
            <Field label="4-digit PIN" htmlFor="login-pin" error={pinFault}>
              <OtpInput
                id="login-pin"
                length={4}
                value={pin}
                onChange={(next) => {
                  setPin(next);
                  wipeFault();
                }}
                label="4-digit PIN"
                masked
                invalid={Boolean(pinFault)}
                autoFocus
              />
            </Field>
            <Button
              size="lg"
              block
              className="mt-[22px]"
              type="submit"
              disabled={checkingPin || pin.length !== 4}
            >
              {checkingPin ? "Checking…" : "Enter the clinic"}
            </Button>
            <Button
              variant="link"
              className="mt-3.5 block w-full text-center text-[13px]"
              onClick={() => void requestLogin()}
            >
              Text me a code instead
            </Button>
            <Back
              onClick={() => {
                wipeFault();
                onPhase("login");
              }}
            />
          </form>
        ) : null}
      </Stack>
    </AuthFrame>
  );
}
