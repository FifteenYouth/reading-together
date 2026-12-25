"use client";
import { VTLink } from "@/components/chrome/VTLink";
import type { ShelfBook } from "@/lib/views";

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
        <p>书脊厚薄按字数比例呈现。悬停抽出，书本会侧身露出真实封面。</p>
      </div>
      <div className="shelf reveal" role="list">
        {books.map((b) => {
          const depth = Math.round(b.h * 0.66); // 封面宽度（3D 进深）
          return (
            <VTLink
              key={b.seq}
              href={`/rounds/${b.seq}`}
              className="book3d"
              role="listitem"
              aria-current={currentSeq === b.seq ? "true" : undefined}
              aria-label={`第 ${b.seq} 轮 ${b.title}`}
              style={
                {
                  "--bg": b.bg,
                  ...(b.fg ? { "--fg": b.fg } : {}),
                  "--h": `${b.h}px`,
                  "--w": `${b.w}px`,
                  "--d": `${depth}px`,
                } as React.CSSProperties
              }
            >
              {b.status === "active" && <span className="book-live">● 进行中</span>}
              {b.status === "planned" && <span className="book-live planned">待开始</span>}

              <span className="book-inner">
                {/* 书脊（平时朝前） */}
                <span className="book-face book-spine">
                  {b.status === "active" && <span className="spine-ribbon" aria-hidden="true" />}
                  <span className="r">{b.roman}</span>
                  <span
                    className="t"
                    style={[...b.title].length > 7 ? { fontSize: 15, letterSpacing: ".16em" } : undefined}
                  >
                    {b.title}
                  </span>
                  <span className="y">{b.year}</span>
                </span>

                {/* 真实封面（悬停旋转后露出） */}
                <span className="book-face book-cover">
                  {b.coverUrl ? (
                    <img src={b.coverUrl} alt="" />
                  ) : (
                    <span className="book-cover-fallback">
                      <span className="r">{b.roman}</span>
                      <b>{b.title}</b>
                      {b.author && <small>{b.author}</small>}
                    </span>
                  )}
                </span>

                {/* 顶部书页切口 */}
                <span className="book-face book-top" aria-hidden="true" />
              </span>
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
