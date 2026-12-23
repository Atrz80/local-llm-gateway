#!/usr/bin/env bash
# Practical end-to-end demo against a running gateway.
#
# Start the gateway first (see README), e.g.:
#   ollama pull llama3.2:1b && ollama pull nomic-embed-text
#   SPRING_PROFILES_ACTIVE=eco mvn spring-boot:run
# then:  ./examples/demo.sh
#
# GATEWAY_URL overrides the default http://localhost:8080.
set -euo pipefail
BASE="${GATEWAY_URL:-http://localhost:8080}"

echo "== Health =="
curl -s "$BASE/api/health"; echo

echo "== Agent with a local tool (no model call, free) =="
curl -s "$BASE/api/agent" -H 'Content-Type: application/json' \
  -d '{"message":"calculate 6 * 7"}'; echo

echo "== Agent chat (small local model) =="
curl -s "$BASE/api/agent" -H 'Content-Type: application/json' \
  -d '{"message":"In one sentence, why run an LLM locally?"}'; echo

echo "== RAG: ingest a note, then ask about it =="
curl -s "$BASE/api/rag/ingest" -H 'Content-Type: application/json' \
  -d '{"source":"notes.md","text":"The gateway caches identical chat requests for ten minutes by default."}'; echo
curl -s "$BASE/api/rag/query" -H 'Content-Type: application/json' \
  -d '{"question":"How long are chat answers cached?","topK":2}'; echo

echo "== Voice status (false/false unless whisper.cpp + Piper are configured) =="
curl -s "$BASE/api/voice/status"; echo
