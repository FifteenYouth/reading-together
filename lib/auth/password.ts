import { hash, verify } from "@node-rs/argon2";

// Argon2id（@node-rs/argon2 默认算法即 Argon2id）
export function hashPassword(pw: string): Promise<string> {
  return hash(pw, { memoryCost: 19456, timeCost: 2, parallelism: 1 });
}

export async function verifyPassword(hashStr: string, pw: string): Promise<boolean> {
  try { return await verify(hashStr, pw); } catch { return false; }
}
