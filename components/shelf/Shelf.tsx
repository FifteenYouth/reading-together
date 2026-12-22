"use client";
import { VTLink } from "@/components/chrome/VTLink";
import type { ShelfBook } from "@/lib/views";

function fmtWords(w: number | null | undefined) {
  if (!w || w <= 0) return null;
  return w >= 10000 ? `${(w / 10000).toFixed(1)} 万字` : `${w} 字`;
}

export function Shelf({ books, currentSeq }: { books: ShelfBook[]; currentSeq?: number | null }) {
  const finished = books.filter((b) => b.status === "finished").length;
  const active = books.find((b) => b.status === "active");

  return (
    <section className="wrap shelf-wrap" id="shelf">
      <div className="sec-head reveal">
        <h3>
          <span className="eyebrow">III. The shelf</span>
          旧书架
        </h3>
        <p>书脊厚薄按真实字数比例呈现。每读完一本，就插回书架，抽出任意一本回到当时的那条河。</p>
      </div>
      <div className="shelf reveal" role="list">
        {books.map((b) => {
          const words = fmtWords(b.wordCount);
          const rating = b.rating && b.rating > 0 ? (b.rating / 10).toFixed(1) : null;
          return (
            <VTLink
              key={b.seq}
              href={`/rounds/${b.seq}`}
              className="spine"
              role="listitem"
              aria-current={currentSeq === b.seq ? "true" : undefined}
              aria-label={`第 ${b.seq} 轮 ${b.title}`}
              style={
                {
                  "--bg": b.bg,
                  ...(b.fg ? { "--fg": b.fg } : {}),
                  "--h": `${b.h}px`,
                  "--w": `${b.w}px`,
                } as React.CSSProperties
              }
            >
              {b.status === "active" && (
                <>
                  <span className="spine-ribbon" aria-hidden="true" />
                  <span className="live">● 进行中</span>
                </>
              )}
              {b.status === "planned" && <span className="live planned">待开始</span>}
              <span className="r">{b.roman}</span>
              <span className="t" style={[...b.title].length > 7 ? { fontSize: 15, letterSpacing: ".16em" } : undefined}>
                {b.title}
              </span>
              <span className="y">{b.year}</span>

              {b.coverUrl && (
                <span className="spine-peek" aria-hidden="true">
                  <img src={b.coverUrl} alt="" />
                  <span className="pk-meta">
                    <b>{b.title}</b>
                    {b.author && <small>{b.author}</small>}
                    <small>{[b.publisher, words, rating ? `★ ${rating}` : null].filter(Boolean).join(" · ")}</small>
                  </span>
                </span>
              )}
            </VTLink>
          );
        })}
        <VTLink className="new-round" href="/rounds/new">开启新一轮</VTLink>
        <div className="end" aria-hidden="true">to be continued</div>
      </div>
      <p className="shelf-hint">
        已共读 {finished} 本{active ? ` · 正在读第 ${active.seq} 本《${active.title}》` : ""}
      </p>
    </section>
  );
}
