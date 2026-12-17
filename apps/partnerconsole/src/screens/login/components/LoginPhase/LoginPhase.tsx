import { useEffect, useRef, useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { Button, Field, Heading, Input, Stack, Text } from "@medmate/ui";
import { IconArrowRight, IconCheck } from "@/components/atoms/Icon";
import type { PharmacyPortalRole } from "@/libs/types";
import { RoleTabs } from "../RoleTabs";
import { useAuthActions } from "@/store/slices/auth";
import {
  loginFieldsSchema,
  otpSchema,
  phoneSchema,
  pinSchema,
  type LoginFields,
} from "@/libs/utils/authUtils/auth.schema";
import type { FieldFault } from "@/libs/utils/authUtils/auth.types";
import { nationalPhoneDigits } from "@/libs/utils/phoneUtils";

const SIGN_UP = "No account uses this phone number. Sign up to continue.";

export function LoginPhase({
  mode,
  role,
  onRole,
  onBack,
  onSignUp,
}: {
  mode: "login" | "signup";
  role: PharmacyPortalRole;
  onRole: (role: PharmacyPortalRole) => void;
  onBack: () => void;
  onSignUp: () => void;
}) {
  const auth = useAuthActions();
  const otpRef = useRef<HTMLInputElement>(null);
  const [otpSent, setOtpSent] = useState(false);
  const [pinMode, setPinMode] = useState(false);
  const [resetPin, setResetPin] = useState(false);
  const [fault, setFault] = useState<FieldFault | null>(null);
  const form = useForm<LoginFields>({
    resolver: zodResolver(loginFieldsSchema),
    defaultValues: { phone: "", otp: "", pin: "" },
  });
  const phone = form.watch("phone");
  const otp = form.watch("otp");
  const pin = form.watch("pin");
  const phoneOk = nationalPhoneDigits(phone).length === 10;
  const expectedRole = mode === "signup" ? "owner" : role;

  useEffect(
    function focusOtp() {
      if (otpSent) otpRef.current?.focus();
    },
    [otpSent],
  );

  function selectRole(next: PharmacyPortalRole) {
    onRole(next);
    setOtpSent(false);
    setPinMode(false);
    setResetPin(false);
    setFault(null);
    form.setValue("otp", "");
    form.setValue("pin", "");
  }

  async function sendCode(purpose: "login" | "pin_reset" | "signup") {
    const parsed = phoneSchema.safeParse(nationalPhoneDigits(phone));
    if (!parsed.success) {
      setFault({
        field: "phone",
        message: parsed.error.issues[0]?.message ?? "Enter a 10-digit mobile number",
      });
      return;
    }
    setFault(null);
    const result = await auth.sendCode(parsed.data, purpose);
    if (result.error || !result.mode) {
      setFault({
        field: purpose === "pin_reset" ? "otp" : "phone",
        message: result.error ?? "Could not send OTP",
      });
      return;
    }
    if (result.mode === "pin") {
      if (purpose === "signup") {
        setFault({
          field: "phone",
          message: "This number is a pharmacy owner. Choose Pharmacy owner to sign in.",
        });
        return;
      }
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
    await sendCode(mode === "signup" ? "signup" : "login");
  }

  async function verify() {
    if (pinMode && !otpSent) {
      const parsed = pinSchema.safeParse(pin);
      if (!parsed.success) return;
      const message = await auth.signInWithPin(phone, parsed.data, expectedRole);
      if (message) setFault({ field: "pin", message });
      return;
    }
    const parsed = otpSchema.safeParse(otp);
    if (!parsed.success) return;
    const purpose = resetPin ? "pin_reset" : mode === "signup" ? "signup" : "login";
    const message = await auth.verifyCode(phone, parsed.data, purpose, expectedRole);
    if (message) setFault({ field: "otp", message });
  }

  function onChangeNumber() {
    setOtpSent(false);
    setPinMode(false);
    setResetPin(false);
    form.setValue("otp", "");
  }

  const heading = otpSent
    ? "Enter the OTP"
    : pinMode
      ? "Enter your PIN"
      : mode === "signup"
        ? "Create your pharmacy"
        : "Log in to continue";
  const subtitle = otpSent
    ? `We sent a 6-digit code to ${phone}.`
    : pinMode
      ? `Signing in as ${phone}.`
      : "Your pharmacy, on one screen.";

  return (
    <Stack className="animate-[pd-ob-in_0.25s_ease] motion-reduce:animate-none">
      <Heading level={2} className="font-display text-[1.5rem]">
        {heading}
      </Heading>
      <Text className="mt-1.5 mb-[22px] text-[13.5px] text-muted">{subtitle}</Text>
      {!otpSent && !pinMode && mode === "login" ? (
        <RoleTabs value={role} onChange={selectRole} className="mb-5" />
      ) : null}
      {!otpSent && !pinMode ? (
        <Stack className="gap-0">
          <Field
            label="Mobile number"
            htmlFor="login-phone"
            error={fault?.field === "phone" ? fault.message : undefined}
            data-field="phone"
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
                value={phone}
                onChange={(event) => {
                  form.setValue("phone", nationalPhoneDigits(event.target.value));
                  setFault(null);
                }}
                onKeyDown={(event) => {
                  if (event.key === "Enter") void continuePhone();
                }}
                placeholder="9886012345"
                autoFocus
                aria-invalid={fault?.field === "phone"}
              />
            </Stack>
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
          {mode === "login" && fault?.field === "phone" && fault.message === SIGN_UP ? (
            <Button
              variant="link"
              className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-[13px]"
              onClick={onSignUp}
            >
              Sign up
            </Button>
          ) : null}
        </Stack>
      ) : null}
      {pinMode && !otpSent ? (
        <Stack className="gap-0">
          <Field
            label="4-digit PIN"
            htmlFor="login-pin"
            error={fault?.field === "pin" ? fault.message : undefined}
            data-field="pin"
          >
            <Input
              id="login-pin"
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
          <Button
            variant="link"
            className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-[13px]"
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
            <IconCheck size={16} /> {mode === "signup" ? "Verify & continue" : "Verify & log in"}
          </Button>
          <Button
            variant="link"
            className="mt-3.5 block w-full px-1.5 py-1.5 text-center text-[13px]"
            onClick={onChangeNumber}
          >
            ← Change number
          </Button>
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
