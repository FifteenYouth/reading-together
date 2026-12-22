import { NextResponse, type NextRequest } from "next/server";

const PUBLIC = [/^\/login$/, /^\/register$/, /^\/api\/auth\/login$/, /^\/api\/auth\/register$/, /^\/api\/ingest$/, /^\/robots\.txt$/, /^\/hero\//, /^\/favicon/, /^\/manifest/, /^\/icon/];

export function middleware(req: NextRequest) {
  const { pathname } = req.nextUrl;
  if (PUBLIC.some((r) => r.test(pathname))) return NextResponse.next();
  if (req.cookies.get("rt_session")?.value) return NextResponse.next();
  if (pathname.startsWith("/api/")) {
    return NextResponse.json({ error: { code: "unauthorized", message: "请先登录" } }, { status: 401 });
  }
  const url = req.nextUrl.clone();
  url.pathname = "/login";
  url.search = pathname === "/" ? "" : `?next=${encodeURIComponent(pathname + req.nextUrl.search)}`;
  return NextResponse.redirect(url);
}

export const config = {
  matcher: ["/((?!_next/static|_next/image|.*\\.(?:webp|png|jpg|svg|ico|woff2?)$).*)"],
};
