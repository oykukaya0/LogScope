# LogScope · HTTP observability lab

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

Optional PostgreSQL: set DB_PASSWORD and SCOPE_PASSWORD locally and run `docker compose up --build` instead of the H2 instance. The server is intended for trusted localhost use without authentication. It does not poll external services. It removes records older than a day hourly. The implementation loads the last window into memory for analysis, suitable for small development workloads. For heavy traffic use SQL rollups or a time-series database.

## Verification

Run `mvn test`. The test suite checks duplicate delivery, validation, grouping, filtering, percentiles, time windows and simulation isolation using in-memory H2. The CI definition adds a JavaScript syntax check.
