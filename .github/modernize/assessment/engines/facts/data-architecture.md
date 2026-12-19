# Data Architecture & Persistence Layer

The application reads user records from one MongoDB collection and writes enriched contract documents to another. Redis caches user lookups, while Elasticsearch stores a history of processing transitions.

## Database Configuration

| Service/Module | DB Type | Profile | Driver | Connection | Migration Tool |
| --- | --- | --- | --- | --- | --- |
| estudos-java-spring-boot | MongoDB | Default/local | Spring Data MongoDB driver | MongoDB URI from environment; local database `estudos` | None |
| estudos-java-spring-boot | Redis | Default/local | Spring Data Redis / Lettuce | Host and port from environment | Not applicable |
| estudos-java-spring-boot | Elasticsearch | Default/local | Spring Data Elasticsearch client | Elasticsearch URI from environment | None |
| estudos-java-spring-boot | Kafka | Default/local | Spring Kafka | Bootstrap servers from environment | Kafka topics managed by the application/framework |

## Data Ownership per Service

| Service | Tables Owned | ORM Framework | Caching | Notes |
| --- | --- | --- | --- | --- |
| Contract processing application | `contratacoes`, process-transition index | Spring Data MongoDB, Spring Data Elasticsearch | Redis | Reads `usuarios`; writes enriched contract snapshots and status history |
| User data source | `usuarios` | MongoDB document mapping | None assumed | Collection is read by CPF field `document`; ownership and updates are outside this processing flow |

## Entity Model

The MongoDB relationship shown below is logical: a contract embeds a snapshot of user fields, without a database-enforced foreign key. Elasticsearch stores a separate record for each process transition.

<!-- mermaid-checked: every attribute is `<type> <name> [<key>] ["<description>"]` with at most one of PK/FK/UK, no \n in descriptions, no {} in descriptions, every relationship label is double-quoted -->
```mermaid
erDiagram
    USUARIO ||--o{ CONTRATACAO : "user snapshot by document"
    CONTRATACAO ||--o{ STATUS_TRANSITION : "records process history"
    USUARIO {
        string document
        string nome
        string sobrenome
        string endereco
        string telefone
    }
    CONTRATACAO {
        string id PK "MongoDB id equals eventId"
        string eventId
        string document
        string notificationType
        string message
        date eventDate
        string nome
        string sobrenome
        string endereco
        string telefone
        datetime processedAt
    }
    STATUS_TRANSITION {
        string id PK "Elasticsearch id equals transitionId"
        string eventId
        string status
        string action
        int attempt
        datetime occurredAt
        string errorType
    }
```

`Usuario` maps the `usuarios` collection. `ContratacaoDocument` maps `contratacoes`; its MongoDB `_id` is the event ID, allowing repeated delivery to replace the same contract document. `StatusProcessamentoDocument` maps the Elasticsearch index `controle-processamento-contratacoes`; its ID combines event ID, attempt, and action so repeated delivery of a transition is idempotent while different transitions remain in history.

## Key Repository Methods

| Service | Repository | Notable Methods | Purpose |
| --- | --- | --- | --- |
| Contract processing application | `UsuarioService` / `MongoTemplate` | `findOne(query, Usuario.class, "usuarios")` | Find a user by `document` after a Redis cache miss |
| Contract processing application | `ContratacaoService` / `MongoTemplate` | `save(document, "contratacoes")` | Insert or replace the enriched contract by event ID |
| Contract processing application | `StatusIndexListener` / `ElasticsearchOperations` | `save(document, IndexCoordinates)` | Index one status-history transition |

## Caching Strategy

`UsuarioService` implements cache-aside lookup with `StringRedisTemplate`. The Redis key is `usuario:document:<sha256(document)>`, avoiding the full CPF in the key; values are JSON user records with a two-hour TTL. On a miss, the service queries MongoDB and populates the cache only when a user is found. Cache errors and invalid JSON are surfaced rather than silently treated as misses.

## Data Ownership Boundaries

MongoDB stores both the source `usuarios` collection and the application-owned `contratacoes` collection in the local `estudos` database. The application reads users directly by `document` and writes an embedded snapshot to each contract. Redis is an expendable cache, not the source of truth. Kafka status events decouple contract processing from Elasticsearch indexing; MongoDB remains the authoritative enriched contract store, while Elasticsearch is a searchable processing-history projection. No schema migration tool is configured.

### Data Classification & Sensitivity

| Entity | Sensitive Fields | Classification (PII/PHI/PCI/None) | Controls in Place |
| --- | --- | --- | --- |
| `Usuario` | `document`, `nome`, `sobrenome`, `endereco`, `telefone` | PII | CPF is hashed in Redis keys and omitted from Elasticsearch status events; local MongoDB and Redis have no encryption, authentication, or field-level access controls |
| `ContratacaoDocument` | `document`, `nome`, `sobrenome`, `endereco`, `telefone`, `message` | PII | Stored in MongoDB; local Compose has no authentication or TLS |
| `StatusProcessamentoDocument` | `eventId`, `errorType` | None expected | Does not include full CPF or user profile fields; Elasticsearch security is disabled in local Compose |
