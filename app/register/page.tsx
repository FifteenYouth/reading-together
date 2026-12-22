import { Suspense } from "react";
import { redirect } from "next/navigation";
import { getCurrentUser } from "@/lib/auth/session";
import { LoginScreen } from "@/components/LoginScreen";

export default async function RegisterPage() {
  const user = await getCurrentUser();
  if (user) redirect("/");
  return (
    <Suspense fallback={null}>
      <LoginScreen initialMode="register" />
    </Suspense>
  );
}
