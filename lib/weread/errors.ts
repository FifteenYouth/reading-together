export type WereadErrorKind = "auth" | "network" | "rate_limit" | "api" | "schema";

export class WereadError extends Error {
  constructor(public kind: WereadErrorKind, message: string, public code?: string | number) {
    super(message);
  }
}

/** 给用户看的话：不出现 errcode、HTTP 状态码、接口名 */
export function friendlyMessage(kind: WereadErrorKind | string | null | undefined): string {
  switch (kind) {
    case "auth": return "微信读书连接已失效，请重新连接";
    case "network": return "微信读书暂时没有回应，稍后会自动再试";
    case "rate_limit": return "同步太频繁了，过一会儿再试";
    case "schema": return "同步遇到了新情况，已通知维护者";
    case "api": return "这次没取到数据，已记下原因";
    default: return "这次没取到数据，已记下原因";
  }
}

const AUTH_HINT = /(key|token|鉴权|授权|登录|失效|过期|unauthor|invalid)/i;
const RATE_HINT = /(频繁|限流|frequen|rate)/i;

export function mapWereadError(errcode: number | string, errmsg?: string): WereadError {
  const msg = String(errmsg ?? "");
  if (RATE_HINT.test(msg)) return new WereadError("rate_limit", msg, errcode);
  if (AUTH_HINT.test(msg) || errcode === -2010 || errcode === 401) return new WereadError("auth", msg, errcode);
  return new WereadError("api", msg || "unknown", errcode);
}
