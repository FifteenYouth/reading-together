#!/usr/bin/env bash
set -euo pipefail

DATA_DIR="${DENGYE_DATA_DIR:-/opt/dengye-data}"
OUT_DIR="${1:-$(pwd)}"
STAMP="$(date +%Y%m%d-%H%M%S)"
ARCHIVE="${OUT_DIR}/dengye-backup-${STAMP}.tar.gz"
TMP_DIR="$(mktemp -d)"

cleanup() {
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

echo "[1/3] 正在为 SQLite 生成一致热快照..."
mkdir -p "${TMP_DIR}/db"
if docker ps --format '{{.Names}}' | grep -qx "dengye-api"; then
  docker exec dengye-api node -e "
    import { DatabaseSync } from 'node:sqlite';
    const db = new DatabaseSync('/data/db/dengye.db');
    db.exec(\"VACUUM INTO '/data/db/dengye-snapshot.db'\");
    db.close();
  "
  mv "${DATA_DIR}/db/dengye-snapshot.db" "${TMP_DIR}/db/dengye.db"
else
  cp "${DATA_DIR}/db/dengye.db" "${TMP_DIR}/db/dengye.db"
fi

echo "[2/3] 正在打包电子书、封面、头像与密钥..."
for sub in books covers avatars; do
  if [ -d "${DATA_DIR}/${sub}" ]; then
    cp -a "${DATA_DIR}/${sub}" "${TMP_DIR}/${sub}"
  fi
done
if [ -f "${DATA_DIR}/.app_secret_key" ]; then
  cp -a "${DATA_DIR}/.app_secret_key" "${TMP_DIR}/.app_secret_key"
fi

echo "[3/3] 正在生成归档文件..."
tar -czf "$ARCHIVE" -C "$TMP_DIR" .
echo "✅ 备份完成：${ARCHIVE}"
echo "换机时将其上传到新服务器后运行：./scripts/restore.sh ${ARCHIVE}"
