import { useEffect, useRef, useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { Button, Field, Heading, Input, PhoneInput, Stack, Text } from "@medmate/ui";
import { IconArrowRight, IconCheck } from "@/components/atoms/Icon";
import type { OtpPurpose } from "@/libs/types";
import { useAuthActions } from "@/store/slices/auth";
import {
  loginFieldsSchema,
  otpSchema,
  phoneSchema,
  pinSchema,
  type LoginFields,
} from "@/libs/utils/authUtils/auth.schema";
import type { FieldFault } from "@/libs/utils/authUtils/auth.types";
import { displayPhone } from "@/libs/utils/phoneUtils";

/** The number, then what the server asks for: the PIN, or a code for one of the purposes. */
type Step = "phone" | "pin" | OtpPurpose;

export function LoginPhase({ onBack }: { onBack: () => void }) {
  const auth = useAuthActions();
  const otpRef = useRef<HTMLInputElement>(null);
  const [step, setStep] = useState<Step>("phone");
  const [fault, setFault] = useState<FieldFault | null>(null);
  const form = useForm<LoginFields>({
    resolver: zodResolver(loginFieldsSchema),
    defaultValues: { phone: "", otp: "", pin: "" },
  });
  const phone = form.watch("phone");
  const otp = form.watch("otp");
  const pin = form.watch("pin");
  const phoneOk = /^[0-9]{10}$/.test(phone);
  const otpSent = step !== "phone" && step !== "pin";

  useEffect(
    function focusOtp() {
      if (otpSent) otpRef.current?.focus();
    },
    [otpSent],
  );

  async function sendCode(purpose: "login" | "pin_reset") {
    const parsed = phoneSchema.safeParse(phone);
    if (!parsed.success) {
      setFault({
        field: "phone",
        message:
          parsed.error.issues[0]?.message ??
          "Enter a 10-digit mobile number, with no spaces or country code.",
      });
      return;
    }
    setFault(null);
    const result = await auth.sendCode(parsed.data, purpose);
    if (result.error || !result.mode) {
      setFault({
        field: purpose === "pin_reset" ? "pin" : "phone",
        message: result.error ?? "Could not send OTP",
      });
      return;
    }
    if (result.mode === "pin") {
      setStep("pin");
      form.setValue("pin", "");
      return;
    }
    setStep(result.mode === "signup" ? "signup" : purpose);
    form.setValue("otp", "");
  }

  async function continuePhone() {
    if (!phoneOk) return;
    await sendCode("login");
  }

  async function signIn() {
    const parsed = pinSchema.safeParse(pin);
    if (!parsed.success) return;
    const message = await auth.signInWithPin(phone, parsed.data);
    if (message) setFault({ field: "pin", message });
  }

  async function verify(purpose: OtpPurpose) {
    const parsed = otpSchema.safeParse(otp);
    if (!parsed.success) return;
    const message = await auth.verifyCode(phone, parsed.data, purpose);
    if (message) setFault({ field: "otp", message });
  }

  function onChangeNumber() {
    setStep("phone");
    form.setValue("otp", "");
  }

  const heading =
    step === "phone"
      ? "Log in or register"
      : step === "pin"
        ? "Enter your PIN"
        : step === "signup"
          ? "Create your pharmacy"
          : "Enter the OTP";
  const subtitle =
    step === "phone"
      ? "Enter your mobile number to continue."
      : step === "pin"
        ? `Signing in as ${displayPhone(phone)}.`
        : `We sent a 6-digit code to ${displayPhone(phone)}.`;

  return (
    <Stack className="animate-[pd-ob-in_0.25s_ease] motion-reduce:animate-none max-[860px]:text-center">
      <Heading level={2} className="text-2xl">
        {heading}
      </Heading>
      <Text className="mt-1.5 mb-[22px] text-sm text-muted">{subtitle}</Text>
      {step === "signup" ? (
        <Text className="mb-5 text-13 text-ink" role="status">
          This number is new. Verifying it registers a new pharmacy. Joining as staff? Ask the owner
          to add you first.
        </Text>
      ) : null}
      {step === "phone" ? (
        <Stack className="gap-0">
          <Field
            label="Mobile number"
            htmlFor="login-phone"
            error={fault?.field === "phone" ? fault.message : undefined}
            data-field="phone"
          >
            <PhoneInput
              id="login-phone"
              className="text-left"
              value={phone}
              onChange={(digits) => {
                form.setValue("phone", digits);
                setFault(null);
              }}
              onKeyDown={(event) => {
                if (event.key === "Enter") void continuePhone();
              }}
              autoFocus
              aria-invalid={fault?.field === "phone"}
            />
          </Field>
          <Button
            size="lg"
            block
            className="mt-[22px]"
            disabled={!phoneOk}
            onClick={() => void continuePhone()}
          >
            Continue <IconArrowRight size={16} />
          </Button>
        </Stack>
      ) : null}
      {step === "pin" ? (
        <Stack className="gap-0">
          <Field
            label="4-digit PIN"
            htmlFor="login-pin"
            error={fault?.field === "pin" ? fault.message : undefined}
            data-field="pin"
          >
            <Input
              id="login-pin"
              className="text-center text-2xl font-extrabold tracking-[0.28em]"
              inputMode="numeric"
              maxLength={4}
              type="password"
              value={pin}
              onChange={(event) => form.setValue("pin", event.target.value.replace(/\D/g, ""))}
              onKeyDown={(event) => {
                if (event.key === "Enter") void signIn();
              }}
              placeholder="••••"
              autoFocus
              aria-invalid={fault?.field === "pin"}
            />
          </Field>
          <Button
            size="lg"
            block
            className="mt-[22px]"
            disabled={pin.length !== 4}
            onClick={() => void signIn()}
          >
            <IconCheck size={16} /> Log in
          </Button>
          <Button
            variant="link"
            className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-13"
            onClick={() => void sendCode("pin_reset")}
          >
            Forgot PIN
          </Button>
          <Button
            variant="link"
            className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-13"
            onClick={onChangeNumber}
          >
            ← Change number
          </Button>
        </Stack>
      ) : null}
      {otpSent ? (
        <Stack className="gap-0">
          <Field
            label="6-digit OTP"
            htmlFor="login-otp"
            error={fault?.field === "otp" ? fault.message : undefined}
            data-field="otp"
          >
            <Input
              id="login-otp"
              ref={otpRef}
              className="text-center text-2xl font-extrabold tracking-[0.28em]"
              inputMode="numeric"
              maxLength={6}
              value={otp}
              onChange={(event) => form.setValue("otp", event.target.value.replace(/\D/g, ""))}
              onKeyDown={(event) => {
                if (event.key === "Enter") void verify(step);
              }}
              placeholder="••••••"
              aria-invalid={fault?.field === "otp"}
            />
          </Field>
          <Button
            size="lg"
            block
            className="mt-[22px]"
            disabled={otp.replace(/\D/g, "").length !== 6}
            onClick={() => void verify(step)}
          >
            <IconCheck size={16} /> {step === "signup" ? "Verify & continue" : "Verify & log in"}
          </Button>
          <Text className="mt-3.5 text-center text-xs text-muted">
            No SMS after a minute? Check the number and send the code again with "Change number".
          </Text>
          <Button
            variant="link"
            className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-13"
            onClick={onChangeNumber}
          >
            ← Change number
          </Button>
        </Stack>
      ) : null}
      <Stack direction="row" justify="center" className="mt-[18px]">
        <Button
          variant="link"
          className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-13"
          onClick={onBack}
        >
          ← Back
        </Button>
      </Stack>
      <Text className="mt-4 text-center text-xs text-faint">
        By continuing you agree to the{" "}
        <a
          href="https://nammamedmate.com/terms"
          target="_blank"
          rel="noopener noreferrer"
          className="text-mid underline-offset-2 hover:underline"
        >
          Terms of Service
        </a>{" "}
        &{" "}
        <a
          href="https://nammamedmate.com/privacy"
          target="_blank"
          rel="noopener noreferrer"
          className="text-mid underline-offset-2 hover:underline"
        >
          Privacy Policy
        </a>
        .
      </Text>
    </Stack>
  );
}
