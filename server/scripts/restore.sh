#!/usr/bin/env bash
set -euo pipefail

if [ $# -lt 1 ]; then
  echo "用法：$0 <dengye-backup-xxxx.tar.gz> [目标数据目录]"
  exit 1
fi

ARCHIVE="$1"
DATA_DIR="${2:-${DENGYE_DATA_DIR:-/opt/dengye-data}}"

if [ ! -f "$ARCHIVE" ]; then
  echo "错误：找不到备份文件 ${ARCHIVE}"
  exit 1
fi

echo "[1/3] 准备目标目录 ${DATA_DIR}..."
mkdir -p "$DATA_DIR"
tar -xzf "$ARCHIVE" -C "$DATA_DIR"
chown -R 1000:1000 "$DATA_DIR" 2>/dev/null || true

echo "[2/3] 启动 / 重启服务..."
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "${SCRIPT_DIR}/.."
docker compose up -d --build

echo "[3/3] 等待健康检查..."
sleep 2
curl -fsS "http://127.0.0.1:${BIND_PORT:-8787}/api/health" && echo ""
echo "✅ 恢复并启动完成！"
