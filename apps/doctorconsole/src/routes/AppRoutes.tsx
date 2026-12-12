import { useState } from "react";
import { AuthScreen, type Phase } from "@/screens/auth";
import { HomeScreen } from "@/screens/home";
import { useAppSelector } from "@/store/hooks";
import { selectSession } from "@/store/slices/auth";

export function AppRoutes() {
  const session = useAppSelector(selectSession);
  const [phase, setPhase] = useState<Phase>(session ? "home" : "intro");

  if (phase === "home" && session) {
    return (
      <HomeScreen onSetPin={() => setPhase("set-pin")} onSignedOut={() => setPhase("intro")} />
    );
  }

  return <AuthScreen phase={phase === "home" ? "intro" : phase} onPhase={setPhase} />;
}
