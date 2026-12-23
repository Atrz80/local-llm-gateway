# local-llm-gateway

A small, free, fully local LLM gateway built with **Java 21 + Spring Boot 3 (WebFlux)** on top of [Ollama](https://ollama.com). It gives my other personal projects one clean API for voice, multi-agent chat, streaming, embeddings and a tiny in-memory RAG, without sending anything to a cloud provider or paying per token.

This is a personal project I built for my own use, with AI assistance along the way. It favours simple, readable code over cleverness: no database, no message broker, no accounts. Just a gateway in front of a local model.

## Why

- **Private by default** — prompts and documents never leave the machine.
- **Free** — Ollama + open-weight models (Llama 3.2, nomic-embed-text, …) cost nothing to run.
- **One API for everything** — chat, token streaming (SSE), embeddings and RAG behind consistent endpoints, with rate limiting and response caching built in.
- **Easy to embed** — any of my side projects can call `http://localhost:8080/api/...` instead of talking to Ollama directly.

## Architecture

```
voice ──► whisper.cpp (STT, optional) ──┐
text  ──────────────────────────────────┤
                                        ▼
                          RouterAgent (rules first, tiny model if unsure)
                             ├─► ToolAgent      time · calculator · notes (free, local)
                             ├─► PlannerAgent   short plan, small model
                             └─► ResponderAgent small model, escalates only if needed
                                        │
                          local-llm-gateway (Spring Boot / WebFlux, :8080)
                          rate limit · cache · token budgets · concurrency cap
                                        ▼
                          Ollama (:11434) ── 1B/3B everyday · larger on escalation
                                        │
voice ◄── Piper (TTS, optional) ◄───────┘
```

| Piece | What it does |
|---|---|
| `OllamaClient` | Reactive client for Ollama's HTTP API (`/api/chat`, `/api/embed`, `/api/tags`) |
| `ChatController` | `POST /api/chat` (cached) and `POST /api/chat/stream` (SSE tokens) |
| `EmbeddingController` | `POST /api/embeddings` |
| `RagService` + `InMemoryVectorStore` | Chunking with overlap, brute-force cosine similarity, answer grounded in retrieved chunks |
| `ResponseCache` | In-memory TTL cache for identical chat requests |
| `RateLimitFilter` | Fixed-window limit per client (`X-Client-Id` header or IP) |

The RAG store is intentionally in-memory and brute-force: it is fine for personal documents (thousands of chunks) and keeps the project dependency-free. The interface is small enough to swap in pgvector or Qdrant later.

## Run it (free, local)

### Option A — Docker Compose (Ollama + gateway)

```bash
docker compose up --build

# pull the models once (stored in a Docker volume)
docker compose exec ollama ollama pull llama3.2
docker compose exec ollama ollama pull nomic-embed-text
```

### Option B — Ollama on the host + Maven

```bash
# 1. Install Ollama from https://ollama.com, then:
ollama pull llama3.2
ollama pull nomic-embed-text
ollama serve

# 2. Run the gateway (Java 21 + Maven required)
mvn spring-boot:run
```

### Configuration

Everything is configured through environment variables (see `.env.example`):

| Variable | Default | Meaning |
|---|---|---|
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Where Ollama is listening |
| `OLLAMA_DEFAULT_MODEL` | `llama3.2` | Chat model when the request does not name one |
| `OLLAMA_EMBEDDING_MODEL` | `nomic-embed-text` | Embedding model |
| `SERVER_PORT` | `8080` | Gateway port |
| `CACHE_TTL` | `10m` | How long identical chat answers are cached |
| `CACHE_MAX_ENTRIES` | `500` | Cache size cap |
| `RATE_LIMIT_RPM` | `60` | Requests per minute per client |

## API

### Chat

```bash
curl -s localhost:8080/api/chat -H 'Content-Type: application/json' -d '{
  "messages": [{"role": "user", "content": "Explain cosine similarity in one sentence."}]
}'
# {"model":"llama3.2","content":"...","cached":false}
```

### Streaming chat (Server-Sent Events)

```bash
curl -N localhost:8080/api/chat/stream -H 'Content-Type: application/json' -d '{
  "messages": [{"role": "user", "content": "Write a haiku about local LLMs."}]
}'
```

### Embeddings

```bash
curl -s localhost:8080/api/embeddings -H 'Content-Type: application/json' -d '{
  "input": "Spring Boot microservices"
}'
# {"model":"nomic-embed-text","embedding":[0.012, -0.034, ...]}
```

### Models and health

```bash
curl -s localhost:8080/api/models
curl -s localhost:8080/api/health
# {"gateway":"up","ollama":"up"}
```

### Mini RAG

```bash
# Ingest a document (chunked + embedded, kept in memory)
curl -s localhost:8080/api/rag/ingest -H 'Content-Type: application/json' -d '{
  "source": "notes.md",
  "text": "The gateway caches identical chat requests for ten minutes by default..."
}'

# Ask a question grounded in the ingested text
curl -s localhost:8080/api/rag/query -H 'Content-Type: application/json' -d '{
  "question": "How long are chat answers cached?",
  "topK": 4
}'
# {"answer":"...","sources":[{"source":"notes.md","text":"...","score":0.81}]}

# Clear the in-memory store
curl -s -X DELETE localhost:8080/api/rag
```

## Voice (optional, local, free)

Speech in and out without any cloud service:

- **STT:** [whisper.cpp](https://github.com/ggerganov/whisper.cpp) `whisper-server` over HTTP.
  Recommended small models: `ggml-tiny-q5_1` (~30 MB, fastest) or `ggml-base-q5_1` (~60 MB, better accuracy).
- **TTS:** [Piper](https://github.com/rhasspy/piper) as a local process. A `low`/`medium` voice is 20-60 MB and synthesizes faster than real time on CPU.
- If either is missing, the API degrades to text: voice endpoints return `503` with a hint, and a TTS failure never loses the text answer.

```bash
# whisper.cpp server (example)
./whisper-server -m models/ggml-base-q5_1.bin --port 8081

VOICE_ENABLED=true PIPER_MODEL=/path/to/es_ES-voice.onnx mvn spring-boot:run

# Audio in, spoken + written answer out
curl -s localhost:8080/api/voice/chat -F file=@question.wav
# {"transcript":"...","reply":"...","intent":"CHAT","agentsUsed":["router","responder"],"audioBase64":"..."}

curl -s localhost:8080/api/voice/status
curl -s localhost:8080/api/voice/tts -H 'Content-Type: application/json' \
  -d '{"text":"Hello"}' --output reply.wav
```

**WebSocket:** connect to `ws://localhost:8080/ws/voice`, send one complete WAV
utterance per binary message, receive a JSON text frame
`{transcript, reply, intent}` followed by a binary WAV frame when Piper is configured.

Estimated voice footprint: whisper tiny/base quantized ~100-300 MB RAM while
transcribing, Piper ~50-150 MB per utterance, both idle at ~0 CPU between turns.

## Agents

`POST /api/agent {"message": "..."}` runs a small, explicit pipeline — no agent
framework. LangChain4j and friends are excellent, but they pull a large
dependency tree and hide the flow; here every agent is a plain Spring component
you can read in one sitting, which keeps the jar small and upgrades trivial.

| Agent | Job | Cost |
|---|---|---|
| `RouterAgent` | Classifies intent. **Rules first** (regex, zero cost); the 1B model is consulted only for long, ambiguous input | usually free |
| `ToolAgent` | Runs a matching local tool: time, safe calculator, in-memory notes | free, deterministic |
| `PlannerAgent` | Short numbered plan for complex requests, small model, capped tokens | small |
| `ResponderAgent` | Final answer. Small model by default; escalates to the large model only for plans or long input | small, rarely medium |

Every agent works under a token budget (`AGENT_MAX_CONTEXT_TOKENS`,
`AGENT_MAX_REPLY_TOKENS`): context is trimmed before it reaches the model, and
replies are capped with `num_predict`. Responses include a trace
(`agentsUsed`, `model`) so you can see exactly what ran and what it cost.

**Add a tool** in three steps: implement `Tool` (`name`, `supports`, `execute`),
annotate it `@Component`, done — the `ToolAgent` picks it up automatically.
**Add an agent:** write a small component with one method and call it from
`Agents.Orchestrator`. Keep it stateless and give it a token budget.

## Resource profiles

Pick one with `SPRING_PROFILES_ACTIVE=eco|balanced`. Models are Ollama's
default Q4 quantization unless you pull a smaller tag (e.g. `:q4_0`, `:q2_K`
for extreme cases — quality drops fast below Q4).

| Profile | Models | Context | Concurrency | Estimated RAM |
|---|---|---|---|---|
| `eco` | 1B everyday, 3B escalation | 1024 | 1 | ~2-3 GB total |
| `balanced` | 3B everyday, 8B escalation | 4096 | 2 | ~6-8 GB total |

Other savings, always on: response cache, `keep_alive` so the model stays warm
instead of reloading per request, capped context (`OLLAMA_NUM_CTX`), capped
replies, and a hard concurrency limit so a burst cannot thrash the CPU.
CPU-only is fine for eco; a GPU only changes speed, not the design.

## Practical example

With the gateway running (see "Run it" above), [`examples/demo.sh`](examples/demo.sh)
walks the whole surface in one go: health, an agent answering with a local
tool, an agent chat through the small model, RAG ingest + query, and voice
status. Real output captured against a stubbed Ollama (model answers are the
stub's; with a real model only the `reply`/`answer` text changes):

```text
== Health ==
{"ollama":"up","gateway":"up"}
== Agent with a local tool (no model call, free) ==
{"reply":"6 * 7 = 42","intent":"TOOL","agentsUsed":["router","tool"],"model":"none"}
== Agent chat (small local model) ==
{"reply":"Stubbed answer.","intent":"CHAT","agentsUsed":["router","responder"],"model":"llama3.2:1b"}
== RAG: ingest a note, then ask about it ==
{"totalChunks":1,"source":"notes.md","chunksIngested":1}
{"answer":"Stubbed answer.","sources":[{"source":"notes.md","text":"The gateway caches identical chat requests for ten minutes by default.","score":1.0}]}
== Voice status (false/false unless whisper.cpp + Piper are configured) ==
{"stt":false,"tts":false}
```

Voice session, once whisper.cpp and Piper are configured (illustrative; the
transcript and spoken reply depend on your models):

```bash
curl -s localhost:8080/api/voice/chat -F file=@question.wav
# {"transcript":"calculate six times seven","reply":"6 * 7 = 42",
#  "intent":"TOOL","agentsUsed":["router","tool"],"audioBase64":"<wav>"}
```

## Tests

```bash
mvn test     # unit + integration, no Ollama or GPU needed
mvn verify   # same, plus JaCoCo coverage report and the 70% line gate
```

Unit tests cover the pure logic (chunking, cosine similarity, cache
TTL/eviction, rate limiter windows, rule routing, token budgets, calculator,
notes). Integration tests (`src/test/java/.../it/`) boot the real Spring app
on a random port and stub Ollama with **WireMock**: chat and its cache,
NDJSON-to-SSE streaming, embeddings, models/health, RAG ingest + query, agent
tool and model paths, voice degradation, validation, and 502 handling when
Ollama errors or is down.

Why WireMock and not Testcontainers: Ollama is the only external dependency,
and its contract is plain HTTP/JSON. A container would add a heavy image plus
multi-GB model downloads and GPU-less inference to every run, for the same
contract coverage WireMock gives deterministically in seconds. The trade-off
is explicit: model quality itself is not tested here, only that the gateway
speaks Ollama's API correctly.

Coverage report: `target/site/jacoco/index.html` after `mvn verify`
(79% line coverage at the time of writing; the build fails below 70%).

## Roadmap

- [ ] Persist the RAG store (pgvector) so ingested documents survive restarts
- [ ] OpenAI-compatible `/v1/chat/completions` endpoint so existing tools can point at the gateway
- [ ] Streaming voice (partial transcripts over WebSocket)
- [ ] Tool/function calling passthrough
- [ ] Simple web UI for chat + document ingest
- [ ] Per-model metrics (latency, tokens) via Micrometer

## License

MIT — see [LICENSE](LICENSE).

## Try it in GitHub Codespaces

No local setup needed: open the repository, click **Code > Codespaces > Create codespace on main**. The devcontainer installs Java 21, Maven and Ollama, and pulls `llama3.2:1b` and `nomic-embed-text`.

Then in the Codespace terminal:

```bash
ollama serve &
SPRING_PROFILES_ACTIVE=eco mvn spring-boot:run
```

And in a second terminal:

```bash
./examples/demo.sh
```
