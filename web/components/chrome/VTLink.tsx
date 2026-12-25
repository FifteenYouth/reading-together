"use client";
import { useRouter } from "next/navigation";
import Link, { type LinkProps } from "next/link";
import type { AnchorHTMLAttributes, ReactNode } from "react";

type Props = LinkProps & Omit<AnchorHTMLAttributes<HTMLAnchorElement>, keyof LinkProps> & { children: ReactNode };

/** 路由切换时使用 View Transitions API，不支持时自动降级 */
export function VTLink({ href, onClick, children, ...rest }: Props) {
  const router = useRouter();
  return (
    <Link
      href={href}
      {...rest}
      onClick={(e) => {
        onClick?.(e);
        if (e.defaultPrevented || e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0) return;
        const doc = document as Document & { startViewTransition?: (cb: () => void) => void };
        const reduced = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
        if (!doc.startViewTransition || reduced) return;
        e.preventDefault();
        doc.startViewTransition(() => {
          router.push(typeof href === "string" ? href : href.pathname || "/");
        });
      }}
    >
      {children}
    </Link>
  );
}
