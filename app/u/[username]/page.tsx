import { notFound } from "next/navigation";
import { requireUser } from "@/lib/auth/session";
import { getProfile } from "@/lib/db/queries/profile";
import { ProfileScreen } from "@/components/ProfileScreen";

export const dynamic = "force-dynamic";

export default async function UserProfilePage({ params }: { params: Promise<{ username: string }> }) {
  const viewer = await requireUser();
  const { username } = await params;
  const profile = getProfile(decodeURIComponent(username), viewer.id);
  if (!profile) notFound();
  return <ProfileScreen viewer={viewer} profile={profile} />;
}
