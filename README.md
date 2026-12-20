# LogScope · HTTP observability

[Live dashboard](https://oyku-portfolio.vercel.app/logscope/) · [ConversationAI](https://oyku-portfolio.vercel.app/conversation/) · [CI](https://github.com/oykukaya0/LogScope/actions)

## See the integration

Open ConversationAI, assign a ticket, then follow the LogScope link in the footer. The live Java 21 engine computes error groups, nearest-rank P95 and per-minute traffic. A spike requires a five-minute baseline with at least 25 requests and a minute with at least 10 requests, 3 errors and a rise of 10 percentage points. Switch to sample data to see an incident.

The Vercel deployment uses [Cloud.java](src/main/java/dev/logscope/Cloud.java) and the same [Metrics](src/main/java/dev/logscope/Metrics.java) as Spring Boot. A Node adapter verifies a signed HttpOnly session history before passing JSON to the Java process. Only the last 40 response samples within an hour in this browser are available. History resets at deployment and concurrent responses may replace a sample. This is a diagnostics demo, not a durable production log. No conversation content is copied. See [deployment scripts](https://github.com/oykukaya0/oyku-portfolio/blob/main/publish.cjs).

## Spring Boot edition

Java 21 / Spring Boot / JDBC / SQL / JUnit / MockMvc

A local dashboard for discovering which routes account for server errors and how slowly a service responds near the tail of its latency distribution. The Turkish UI has two independent sources. The simulation is generated in memory. Local API data is persisted in H2 by default.

## Try it

Run `java -jar LogScope.jar` from a writable directory or build from source with `mvn clean verify` and run `java -jar target/logscope-1.0.jar`. Visit http://127.0.0.1:8282 and select a 504 group to inspect matching events. Clear it using the filter chip. Switch to Yerel API and send a test event or run send-demo.ps1 from PowerShell. The script adds 24 samples, four of which are 503s.

## Contract

POST /api/events accepts JSON. Example:

~~~json
{"id":"d03ecd9a-5d38-48a1-a771-6491a9374b8f","service":"catalog","route":"/products/{id}","status":503,"ms":921,"detail":"Upstream timeout"}
~~~

Each event needs a new UUID. The primary key rejects duplicates with 409 while the original exists. Invalid input returns 400. Send route templates and safe summaries only. Never include credentials or customer data.

GET /api/panel?minutes=30 accepts 15, 30 or 60 minutes, optional exact service, route and status filters, and demo=true for generated traffic. The server timestamps receipts. One-minute buckets are aligned to the time window. A server failure is a 5xx response. Error groups use service, route and status. P95 is the nearest-rank measurement at ceil(0.95 × count). Text search only filters the most recent 100 visible events.

## Deployment and scope

Optional PostgreSQL: set DB_PASSWORD and SCOPE_PASSWORD locally and run `docker compose up --build` instead of the H2 instance. Without SCOPE_PASSWORD the server is for trusted localhost use only. It does not poll external services. It removes records older than a day hourly. The implementation loads the last window into memory for analysis, suitable for small development workloads. For heavy traffic use SQL rollups or a time-series database.

## Verification

Run `mvn test`. The test suite checks duplicate delivery, validation, grouping, filtering, percentiles, time windows and simulation isolation using in-memory H2. The CI definition adds a JavaScript syntax check.


## Full integration stack

Set unique DB_PASSWORD and SCOPE_PASSWORD values in a private .env. Run docker compose -f compose.yaml -f stack.yaml up --build. Log in to the local dashboard with SCOPE_PASSWORD. A signed one-hour JWT is stored as an HttpOnly cookie. A restart invalidates sessions. API producers use X-Scope-Key with the same secret. Keep this single-operator lab private.

- PostgreSQL holds the source records. Redis caches the default view for three seconds. WebSocket /updates signals clients to reload, with polling fallback.
- Kafka carries a secondary copy to the Elasticsearch index. GET /api/search?q=timeout searches the indexed messages with the session cookie. Export is best effort. SQL expiry does not purge the separate search index. Only use synthetic logs.
- GET /actuator/prometheus exposes metrics. Jaeger at localhost:16686 receives OTLP spans through Micrometer and OpenTelemetry.
- At least 10 requests and a 5xx rate of 10% over five minutes trigger an SMTP alert with a 15-minute cooldown. Mailpit captures messages at localhost:8025. No external recipient is configured.
- For local ConversationAI set LOGSCOPE_URL=http://127.0.0.1:8282/api/events and LOGSCOPE_KEY in the ASP.NET Core process. The public version uses the cookie bridge instead.
