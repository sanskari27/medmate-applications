import type { ReactNode } from "react";
import { Box, Heading, Stack, Text } from "@medmate/ui";
import { Brand } from "@/components/molecules/Brand";
import { Trust } from "@/components/atoms/Trust";

export function AuthFrame({ children }: { children: ReactNode }) {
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
            Reception, the chair, the lab, and the day’s accounts. One sign-in for the practice.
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
