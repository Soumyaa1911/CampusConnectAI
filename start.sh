#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ ! -f .env ]]; then echo "Copy .env.example to .env and configure it; see README.md."; exit 1; fi
while IFS='=' read -r key value || [[ -n "${key:-}" ]]; do
  [[ "$key" =~ ^[A-Z_][A-Z0-9_]*$ ]] || continue
  export "$key=${value%$'\r'}"
done < .env
if [[ "${JWT_SECRET:-}" == REPLACE* || "${ADMIN_PASSWORD:-}" == REPLACE* || "${DB_PASSWORD:-}" == REPLACE* ]]; then echo "Replace the placeholders in .env."; exit 1; fi
command -v java >/dev/null || { echo "Install Java 17+."; exit 1; }
command -v node >/dev/null || { echo "Install Node.js LTS."; exit 1; }
(cd frontend && npm ci --no-audit --no-fund)
(cd backend && ./mvnw spring-boot:run) &
backend_pid=$!
trap 'kill "$backend_pid" 2>/dev/null || true' EXIT INT TERM
echo "Open http://localhost:5173 once both servers have started."
(cd frontend && npm run dev)
