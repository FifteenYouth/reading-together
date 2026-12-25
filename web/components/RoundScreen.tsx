"use client";
import { TopBar, type TopBarUser } from "@/components/chrome/TopBar";
import { Toast, useToast } from "@/components/chrome/Toast";
import { Hero } from "@/components/hero/Hero";
import { TwoLamps } from "@/components/lamps/TwoLamps";
import { DailyMarginalia } from "@/components/marginalia/DailyMarginalia";
import { Shelf } from "@/components/shelf/Shelf";
import type { DaysPage, RoundView, ShelfBook } from "@/lib/views";
import type { SyncStatus } from "@/lib/sync/SyncService";

export function RoundScreen({
  user,
  round,
  days,
  shelf,
  sync,
  names,
}: {
  user: TopBarUser & { id: number };
  round: RoundView;
  days: DaysPage;
  shelf: ShelfBook[];
  sync: SyncStatus;
  names: string;
}) {
  const { msg, show } = useToast();
  return (
    <>
      <TopBar user={user} initialSync={sync} roundSeq={round.seq} onToast={show} />
      <Toast msg={msg} />
      <main>
        <Hero round={round} onToast={show} />
        <TwoLamps round={round} onToast={show} />
        <DailyMarginalia round={round} initialPage={days} me={{ initial: user.initial, color: user.color, accentColor: user.accentColor, avatarUrl: user.avatarUrl }} onToast={show} />
        <Shelf books={shelf} currentSeq={round.seq} />
        <footer className="wrap">
          <p>同一页纸，两处灯火。</p>
          <small>READING TOGETHER · {names} · SINCE 2026</small>
        </footer>
      </main>
    </>
  );
}
