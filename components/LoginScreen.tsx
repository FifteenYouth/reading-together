"use client";
import { useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { LogoMark } from "@/components/chrome/Logo";
import { ThemeToggle } from "@/components/chrome/ThemeToggle";

export function LoginScreen({ initialMode = "login" }: { initialMode?: "login" | "register" }) {
  const router = useRouter();
  const sp = useSearchParams();
  const next = sp.get("next") || "/";

  const [mode, setMode] = useState<"login" | "register">(initialMode);
  const [username, setUsername] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPw, setConfirmPw] = useState("");
  const [color, setColor] = useState<"maple" | "lamp">("maple");
  const [remember, setRemember] = useState(true);
  const [err, setErr] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  function switchMode(m: "login" | "register") {
    setMode(m);
    setErr(null);
  }

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (!username.trim() || !password) {
      setErr("请填写账号和密码");
      return;
    }
    if (mode === "register") {
      if (!displayName.trim()) {
        setErr("请填写一个昵称");
        return;
      }
      if (password.length < 6) {
        setErr("密码至少 6 位");
        return;
      }
      if (password !== confirmPw) {
        setErr("两次输入的密码不一致");
        return;
      }
    }
    setErr(null);
    setLoading(true);
    try {
      const endpoint = mode === "login" ? "/api/auth/login" : "/api/auth/register";
      const payload = mode === "login"
        ? { username: username.trim(), password, remember }
        : { username: username.trim(), displayName: displayName.trim(), password, color, remember };
      const res = await fetch(endpoint, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setErr(data?.error?.message || (mode === "login" ? "账号或密码不对" : "注册没成功"));
        return;
      }
      const target = next.startsWith("/") && !next.startsWith("//") ? next : "/";
      router.push(target);
      router.refresh();
    } catch {
      setErr("网络不太顺畅，稍后再试");
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="login-shell">
      <div className="login-art" aria-hidden="true">
        <div className="login-poem">
          <div className="vmark">同一页纸<br />两处灯火</div>
          <p>两个人，一本书，隔着一条河读同一页。</p>
          <span className="eyebrow">Reading Together · Private Folio</span>
        </div>
      </div>

      <div className="login-pane">
        <ThemeToggle className="login-theme-btn" />
        <div className="login-card">
          <div className="brand">
            <LogoMark size={38} />
            <b>Reading Together</b>
          </div>

          <div className="auth-tabs" role="tablist" aria-label="登录或注册">
            <button
              type="button"
              role="tab"
              aria-selected={mode === "login"}
              className={mode === "login" ? "active" : ""}
              onClick={() => switchMode("login")}
            >
              登录
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={mode === "register"}
              className={mode === "register" ? "active" : ""}
              onClick={() => switchMode("register")}
            >
              注册
            </button>
          </div>

          <h1>{mode === "login" ? "推门进来" : "点一盏新灯"}</h1>
          <p className="sub">
            {mode === "login"
              ? "私密共读书房，推门进来继续读。"
              : "创建一个账号，之后随时在设置里连接你的微信读书。"}
          </p>

          <form onSubmit={onSubmit}>
            <div className="field">
              <label htmlFor="login-username">账号</label>
              <input
                id="login-username"
                name="username"
                autoComplete="username"
                placeholder={mode === "login" ? "你的登录名" : "字母、数字、下划线或短横线"}
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                autoFocus
              />
            </div>

            {mode === "register" && (
              <>
                <div className="field">
                  <label htmlFor="reg-name">昵称</label>
                  <input
                    id="reg-name"
                    name="displayName"
                    placeholder="显示在共读页上的名字"
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                    maxLength={20}
                  />
                </div>
                <div className="field">
                  <label>挑一盏灯</label>
                  <div className="color-pick">
                    <button type="button" className="color-opt" aria-pressed={color === "maple"} onClick={() => setColor("maple")}>
                      <i style={{ background: "var(--maple)" }} />
                      <span>枫红</span>
                    </button>
                    <button type="button" className="color-opt" aria-pressed={color === "lamp"} onClick={() => setColor("lamp")}>
                      <i style={{ background: "var(--lamp)" }} />
                      <span>灯黄</span>
                    </button>
                  </div>
                </div>
              </>
            )}

            <div className="field">
              <label htmlFor="login-password">密码</label>
              <input
                id="login-password"
                name="password"
                type="password"
                autoComplete={mode === "login" ? "current-password" : "new-password"}
                placeholder={mode === "login" ? "输入密码" : "至少 6 位"}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
            </div>

            {mode === "register" && (
              <div className="field">
                <label htmlFor="reg-confirm">确认密码</label>
                <input
                  id="reg-confirm"
                  name="confirmPassword"
                  type="password"
                  autoComplete="new-password"
                  placeholder="再输入一次密码"
                  value={confirmPw}
                  onChange={(e) => setConfirmPw(e.target.value)}
                />
              </div>
            )}

            <div className="check-row">
              <label>
                <input
                  type="checkbox"
                  checked={remember}
                  onChange={(e) => setRemember(e.target.checked)}
                />
                <span>保持登录（永久有效）</span>
              </label>
              <span className="eyebrow">private folio</span>
            </div>

            {err && <p className="form-err" role="alert">{err}</p>}
            <button
              type="submit"
              className="btn btn-paper"
              style={{ width: "100%" }}
              disabled={loading}
            >
              {loading
                ? (mode === "login" ? "点灯中…" : "创建中…")
                : (mode === "login" ? "点灯进入" : "注册并进入")}
            </button>
          </form>

          <div className="login-foot">
            {mode === "login" ? (
              <>
                还没有账号？{" "}
                <button type="button" className="link-btn" onClick={() => switchMode("register")}>
                  去注册
                </button>
              </>
            ) : (
              <>
                已经有账号？{" "}
                <button type="button" className="link-btn" onClick={() => switchMode("login")}>
                  返回登录
                </button>
              </>
            )}
          </div>
        </div>
      </div>
    </main>
  );
}
