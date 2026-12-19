# API & Service Communication Contracts

The application exposes one HTTP endpoint for accepting contract events and also consumes the same event format from Kafka. Processing is asynchronous after Kafka acknowledges publication.

## Service Catalog

| Service | Port | Category | Purpose |
| --- | --- | --- | --- |
| estudos-java-spring-boot | 8080 | API Layer / Business | Accept events, enrich them, persist contracts, and publish process transitions |
| Kafka | 29092 | Infrastructure | Input events, retry delivery, DLT, and process-status events |
| Redis | 6379 | Infrastructure | Cache user documents for two hours |
| MongoDB | 27017 | Infrastructure | Read `usuarios` and write `contratacoes` |
| Elasticsearch | 9200 | Observability | Store process-transition history in `controle-processamento-contratacoes` |

## API Endpoints Inventory

| Service | Method | Path | Request Type | Response Type |
| --- | --- | --- | --- | --- |
| estudos-java-spring-boot | POST | `/api/v1/contratacoes` | `EventoContratacao` JSON body | `EventoRecebidoResponse`, HTTP 202 after Kafka acknowledges publication; HTTP 400 for invalid JSON or validation errors |

There are no version headers or query parameters; versioning is in the URL. Direct Kafka producers publish the same event JSON to `contratacoes` and should use a stable `eventId` as the Kafka message key.

## Management & Observability Endpoints

| Service | Endpoint | Custom Metrics |
| --- | --- | --- |
| estudos-java-spring-boot | None configured | None configured |

## DTOs & Contracts

- `EventoContratacao` is an immutable Java record used as the HTTP request and Kafka event contract. Its JSON property names include `notification-type` and `event-date`.
- `EventoRecebidoResponse` is an immutable response record containing the generated `eventId` and queue status.
- `StatusProcessamento` is the Kafka status-event contract consumed by the indexer. A deterministic transition identifier makes repeated delivery of the same transition idempotent.
- `ContratacaoDocument` and `StatusProcessamentoDocument` are persistence models, not API response DTOs. Their fields and persistence ownership are described in [data-architecture.md](./data-architecture.md).
- Jackson handles JSON mapping; `LocalDate` is serialized as an ISO date.

## Communication Patterns

- **Synchronous HTTP-to-Kafka:** `POST /api/v1/contratacoes` generates an `eventId`, uses it as the Kafka key, and returns `202 Accepted` only after broker acknowledgement. A failed publish propagates as an HTTP error.
- **Asynchronous processing:** the input topic consumer looks up the user, persists the enriched contract, and publishes a status event. Kafka retry topics use a one-second default backoff and three total attempts; exhausted messages go to a DLT.
- **Status indexing:** a separate Kafka consumer group reads `contratacoes-status` and writes each transition to Elasticsearch. It acknowledges only after indexing succeeds, allowing Kafka redelivery after indexing errors.
- **Data access:** MongoDB is queried directly for `usuarios.document`; the enriched contract is stored in `contratacoes`. Redis is a cache-aside lookup layer with a two-hour TTL.
- **Service discovery:** not used; local endpoints are configured by environment variables and Docker Compose service names.
- **Security posture:** no application authentication, authorization, or TLS is configured. The local Compose stack disables Elasticsearch security and contains CPF and other PII in MongoDB. Do not expose this setup to untrusted networks or use it as-is in production.

## Service Technology Matrix

| Service | Web | Data Access | Discovery | Gateway | Actuator | Cache | Metrics |
| --- | --- | --- | --- | --- | --- | --- | --- |
| estudos-java-spring-boot | Spring MVC | Spring Data MongoDB, ElasticsearchOperations | None | None | Not configured | Redis | Not configured |
| Kafka | None | Kafka topics | Docker Compose DNS | None | Broker healthcheck | None | Not configured |
| Redis | None | Redis protocol | Docker Compose DNS | None | Redis healthcheck | Redis server | Not configured |
| MongoDB | None | MongoDB driver | Docker Compose DNS | None | Mongo ping healthcheck | None | Not configured |
| Elasticsearch | None | Elasticsearch Java client | Docker Compose DNS | None | Cluster healthcheck | None | Not configured |

## Service Communication Sequence

<!-- mermaid-checked: every participant uses `participant Id as "Label"`, no \n in aliases/messages/notes, every alt/opt/loop closed by end, no `:` inside any alias -->
```mermaid
sequenceDiagram
    participant Client as "HTTP Client"
    participant Api as "Spring Boot API"
    participant Input as "Kafka Input Topic"
    participant Worker as "Contract Processor"
    participant Redis as "Redis Cache"
    participant Mongo as "MongoDB"
    participant Retry as "Kafka Retry Topics"
    participant Dlt as "Kafka DLT"
    participant Status as "Kafka Status Topic"
    participant Indexer as "Status Indexer"
    participant Elastic as "Elasticsearch Index"

    Client->>Api: POST contract event JSON
    Api->>Input: Publish with generated eventId key
    Input-->>Api: Broker acknowledgement
    Api-->>Client: 202 Accepted with eventId
    Input-)Worker: Deliver event
    Worker->>Redis: Lookup user by hashed document key
    alt Cache hit
        Redis-->>Worker: User data
    else Cache miss
        Worker->>Mongo: Find usuarios by document
        Mongo-->>Worker: User data
        Worker->>Redis: Cache user for two hours
    end
    alt Processing succeeds
        Worker->>Mongo: Save flat contract document
        Worker-)Status: SUCCESS PROCESSED transition
    else Processing fails
        Worker->>Retry: Schedule retry with backoff
        Retry-)Worker: Redeliver event
        opt Attempts exhausted
            Worker->>Dlt: Publish failed event
            Worker-)Status: FAILED SENT_TO_DLT transition
        end
    end
    Status-)Indexer: Deliver transition
    Indexer->>Elastic: Index transition by transitionId
    Elastic-->>Indexer: Indexed
```
