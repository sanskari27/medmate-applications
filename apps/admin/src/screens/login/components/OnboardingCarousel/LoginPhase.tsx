import { useEffect, useRef, useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { Button, Field, Heading, Input, PhoneInput, Stack, Text } from "@medmate/ui";
import { IconArrowRight, IconCheck } from "@/components/atoms/Icon";
import { useAuthActions } from "@/store/slices/auth";
import {
  loginFieldsSchema,
  otpSchema,
  pinSchema,
  type LoginFields,
} from "@/libs/utils/auth/auth.schema";
import type { FieldFault } from "@/libs/types/auth";
import { RecoveryPhase } from "./RecoveryPhase";

export function LoginPhase({ onBack }: { onBack: () => void }) {
  const auth = useAuthActions();
  const otpRef = useRef<HTMLInputElement>(null);
  const [otpSent, setOtpSent] = useState(false);
  const [pinMode, setPinMode] = useState(false);
  const [resetPin, setResetPin] = useState(false);
  const [recovery, setRecovery] = useState(false);
  const [fault, setFault] = useState<FieldFault | null>(null);
  const form = useForm<LoginFields>({
    resolver: zodResolver(loginFieldsSchema),
    defaultValues: { phone: "", otp: "", pin: "" },
  });
  const phone = form.watch("phone");
  const otp = form.watch("otp");
  const pin = form.watch("pin");
  const phoneOk = /^[0-9]{10}$/.test(phone);

  useEffect(
    function focusOtp() {
      if (otpSent) otpRef.current?.focus();
    },
    [otpSent],
  );

  async function sendCode(purpose: "login" | "pin_reset") {
    setFault(null);
    const result = await auth.sendCode(phone, purpose);
    if (result.error || !result.mode) {
      setFault({
        field: purpose === "pin_reset" ? "otp" : "phone",
        message: result.error ?? "Could not send OTP",
      });
      return;
    }
    if (result.mode === "pin") {
      setPinMode(true);
      setOtpSent(false);
      form.setValue("pin", "");
      return;
    }
    setOtpSent(true);
    setPinMode(false);
    setResetPin(purpose === "pin_reset");
    form.setValue("otp", "");
  }

  async function continuePhone() {
    if (!phoneOk) return;
    await sendCode("login");
  }

  async function verify() {
    if (pinMode && !otpSent) {
      const parsed = pinSchema.safeParse(pin);
      if (!parsed.success) return;
      const message = await auth.signInWithPin(phone, parsed.data);
      if (message) setFault({ field: "pin", message });
      return;
    }
    const parsed = otpSchema.safeParse(otp);
    if (!parsed.success) return;
    const message = await auth.verifyCode(phone, parsed.data, resetPin ? "pin_reset" : "login");
    if (message) setFault({ field: "otp", message });
  }

  function onChangeNumber() {
    setOtpSent(false);
    setPinMode(false);
    setResetPin(false);
    form.setValue("otp", "");
  }

  if (recovery) return <RecoveryPhase phone={phone} onBack={() => setRecovery(false)} />;

  const recoveryLink = (
    <Button
      variant="link"
      className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-[13px]"
      onClick={() => setRecovery(true)}
    >
      No SMS? Use a recovery code
    </Button>
  );

  const heading = otpSent ? "Enter the OTP" : pinMode ? "Enter your PIN" : "Sign in";
  const subtitle = otpSent
    ? `We sent a 6-digit code to ${phone}.`
    : pinMode
      ? "Use the 4-digit PIN for this account."
      : "Enter the mobile number on your platform account.";

  return (
    <Stack className="animate-[pd-ob-in_0.25s_ease] motion-reduce:animate-none">
      <Heading level={2} className="text-[24px]">
        {heading}
      </Heading>
      <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">{subtitle}</Text>
      {!otpSent && !pinMode ? (
        <Stack className="gap-0">
          <Field
            label="Mobile number"
            error={fault?.field === "phone" ? fault.message : undefined}
            data-field="phone"
          >
            <PhoneInput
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
          {recoveryLink}
        </Stack>
      ) : null}
      {pinMode && !otpSent ? (
        <Stack className="gap-0">
          <Field
            label="4-digit PIN"
            error={fault?.field === "pin" ? fault.message : undefined}
            data-field="pin"
          >
            <Input
              className="text-center font-mono text-[22px] font-extrabold tracking-[0.28em]"
              inputMode="numeric"
              maxLength={4}
              type="password"
              value={pin}
              onChange={(event) => form.setValue("pin", event.target.value.replace(/\D/g, ""))}
              onKeyDown={(event) => {
                if (event.key === "Enter") void verify();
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
            onClick={() => void verify()}
          >
            <IconCheck size={16} /> Log in
          </Button>
          <Button
            variant="link"
            className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-[13px]"
            onClick={() => void sendCode("pin_reset")}
          >
            Forgot PIN
          </Button>
        </Stack>
      ) : null}
      {otpSent ? (
        <Stack className="gap-0">
          <Field
            label="6-digit OTP"
            error={fault?.field === "otp" ? fault.message : undefined}
            data-field="otp"
          >
            <Input
              ref={otpRef}
              className="text-center font-mono text-[22px] font-extrabold tracking-[0.28em]"
              inputMode="numeric"
              maxLength={6}
              value={otp}
              onChange={(event) => form.setValue("otp", event.target.value.replace(/\D/g, ""))}
              onKeyDown={(event) => {
                if (event.key === "Enter") void verify();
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
            onClick={() => void verify()}
          >
            <IconCheck size={16} /> Verify & log in
          </Button>
          <Button
            variant="link"
            className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-[13px]"
            onClick={onChangeNumber}
          >
            ← Change number
          </Button>
          <Text className="mt-3.5 text-center text-[12.5px] text-muted">
            No SMS after a minute? Check the number and send the code again with "Change number". An
            admin can also use a recovery code.
          </Text>
          {recoveryLink}
        </Stack>
      ) : null}
      <Stack direction="row" justify="center" className="mt-[18px]">
        <Button
          variant="link"
          className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-[13px]"
          onClick={onBack}
        >
          ← Back
        </Button>
      </Stack>
      <Text className="mt-4 text-center text-[11px] text-faint">
        By continuing you agree to the Terms of Service & Privacy Policy.
      </Text>
    </Stack>
  );
}
