# Architecture Diagram

O sistema recebe eventos por HTTP ou Kafka, enriquece cada evento com dados da collection `usuarios` e salva o resultado em `contratacoes`. O processamento e assincrono depois da publicacao Kafka; cada transicao de processamento e registrada no indice Elasticsearch `controle-processamento-contratacoes`.

## Application Architecture

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart TD
    subgraph Messaging["Mensageria Kafka"]
        KafkaTopic["Topico Kafka de entrada"]
        RetryTopic["Topico Kafka de retry"]
        DltTopic["Topico Kafka DLT"]
        StatusTopic["Topico Kafka de status"]
    end
    subgraph HttpIngress["Entrada HTTP"]
        HttpClient["Cliente HTTP"]
    end
    subgraph Application["Servico Spring Boot"]
        Controller["Controller REST"]
        KafkaPublisher["Publicador Kafka"]
        Listener["Kafka listener"]
        Enrichment["Servico de enriquecimento"]
        UserRepository["Repositorio de usuarios"]
        MongoRepo["Repositorio MongoDB"]
        StatusPublisher["Publicador de status"]
        StatusIndexer["Indexador de status"]
    end
    subgraph CacheLayer["Cache"]
        Redis[("Redis")]
    end
    subgraph UserData["MongoDB usuarios"]
        UserSource[("Collection usuarios")]
    end
    subgraph Persistence["Persistencia"]
        Mongo[("Collection contratacoes")]
        Elasticsearch[("Index controle processamento contratacoes")]
    end

    HttpClient -->|"envia evento"| Controller
    Controller -->|"publica evento"| KafkaPublisher
    KafkaPublisher -->|"envia ao topico"| KafkaTopic
    KafkaTopic -->|"publica eventos"| Listener
    Listener -->|"processa evento"| Enrichment
    RetryTopic -->|"reentrega apos backoff"| Listener
    Enrichment -->|"consulta por document"| Redis
    Redis -->|"cache hit"| Enrichment
    Enrichment -->|"cache miss"| UserRepository
    UserRepository -->|"consulta usuario"| UserSource
    UserSource -->|"retorna usuario"| UserRepository
    UserRepository -->|"dados do usuario"| Enrichment
    Enrichment -->|"grava com TTL de 2 horas"| Redis
    Enrichment -->|"persiste evento enriquecido"| MongoRepo
    MongoRepo -->|"insert ou upsert"| Mongo
    Listener -->|"resultado processado ou retry"| StatusPublisher
    Listener -->|"falha transitoria"| RetryTopic
    Listener -->|"limite excedido"| DltTopic
    Listener -->|"acao retry ou DLT"| StatusPublisher
    StatusPublisher -->|"publica atualizacao"| StatusTopic
    StatusTopic -->|"consome atualizacao"| StatusIndexer
    StatusIndexer -->|"grava transicao por id"| Elasticsearch
```

### Technology Stack Summary

| Layer | Technology | Version | Purpose |
| --- | --- | --- | --- |
| Aplicacao | Java | 21 | Runtime da aplicacao |
| Aplicacao | Spring Boot | 4.2.0 | Container e configuracao da aplicacao |
| API | Spring Web MVC | Gerenciado pelo Spring Boot 4.2.0 | Receber eventos HTTP e publica-los no Kafka |
| Mensageria | Apache Kafka | 4.1.1 no Docker Compose | Receber eventos, retries, DLT e atualizacoes de status |
| Cache | Redis | 7.4 no Docker Compose | Cache de dados de usuario com TTL de 2 horas |
| Persistencia | MongoDB | 8.0 no Docker Compose | Armazenar documentos enriquecidos |
| Observabilidade de processo | Elasticsearch | 9.5.6 no Docker Compose | Armazenar historico de transicoes do processamento |

### Data Storage & External Services

O endpoint `POST /api/v1/contratacoes` publica o JSON recebido no topico `contratacoes`; produtores Kafka tambem podem publicar diretamente, usando um `eventId` estavel como chave. O servico busca `usuarios.document` pelo CPF. O resultado e cacheado no Redis por duas horas, usando uma chave com hash SHA-256 do CPF. O documento plano gravado em `contratacoes` contem o evento original, `eventId`, nome, sobrenome, endereco, telefone e data de processamento. O Spring Kafka cria topicos de retry com backoff (tres tentativas totais e atraso padrao de um segundo) e encaminha falhas esgotadas a `contratacoes-dlt`. O estado e publicado em `contratacoes-status`; o indexador grava uma transicao por documento no indice Elasticsearch pedido. Elasticsearch, Kafka, Redis e MongoDB estao configurados para desenvolvimento local; nao ha autenticacao/TLS nesta configuracao.

### Key Architectural Decisions

- O endpoint REST responde `202 Accepted` depois do ack de publicacao Kafka. O `eventId` gerado vira chave da mensagem e tambem o `_id` do documento de contratacao para permitir reprocessamento idempotente.
- A collection `usuarios` usa o campo `document` para a busca do CPF. Os dados do usuario sao copiados para o documento de contratacao, preservando um snapshot dos dados encontrados naquele processamento.
- O cache-aside usa chave `usuario:document:<sha256>` e TTL de duas horas; misses nao sao cacheados. O CPF completo nao e enviado ao Elasticsearch nem deve ser escrito em logs.
- Spring Kafka administra topicos de retry com backoff e encaminha falhas finais a `contratacoes-dlt`. Os valores padrao sao configuraveis por ambiente.
- O indice de controle guarda historico de transicoes, com `eventId`, `status`, `action`, tentativa, horario e tipo de erro. O identificador deterministico da transicao impede duplicacao no reprocessamento; o Kafka desacopla o processamento da indexacao.

## Component Relationships

O diagrama detalhado abaixo mostra os componentes implementados e as integracoes locais do fluxo de contratacoes.

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart LR
    subgraph cMessaging["Mensageria"]
        cTopic["Topico de entrada"]
        cRetryTopic["Topico de retry"]
        cDlt["Topico DLT"]
        cStatusTopic["Topico de status"]
    end
    subgraph cHttpIngress["Entrada HTTP"]
        cHttpClient["Cliente HTTP"]
    end
    subgraph cPresentation["Consumo"]
        cController["Controller REST"]
        cPublisher["Publicador Kafka"]
        cListener["Kafka listener"]
    end
    subgraph cBusiness["Logica de negocio"]
        cService["Servico de enriquecimento"]
    end
    subgraph cDataAccess["Acesso a dados"]
        cCache["Cache Redis"]
        cUserRepository["Repositorio de usuarios"]
        cRepository["Repositorio de eventos"]
        cMongo["Collection contratacoes"]
    end
    subgraph cInfrastructure["Integracoes e infraestrutura"]
        cUserSource["MongoDB collection usuarios"]
        cStatusPublisher["Publicador de status"]
        cStatusIndexer["Indexador Elasticsearch"]
        cElastic["Indice controle processamento contratacoes"]
    end

    cHttpClient -->|"envia evento"| cController
    cController -->|"publica"| cPublisher
    cPublisher -->|"envia evento"| cTopic
    cTopic -->|"entrega evento"| cListener
    cListener -->|"invoca"| cService
    cRetryTopic -->|"reentrega apos backoff"| cListener
    cListener -->|"falha transitoria"| cRetryTopic
    cService -->|"le e grava cache"| cCache
    cService -->|"cache miss"| cUserRepository
    cUserRepository -->|"busca por document"| cUserSource
    cUserRepository -->|"retorna dados"| cService
    cService -->|"salva documento"| cRepository
    cRepository -->|"upsert por eventId"| cMongo
    cListener -->|"resultado ou retry"| cStatusPublisher
    cListener -->|"tentativas esgotadas"| cDlt
    cStatusPublisher -->|"publica estado"| cStatusTopic
    cStatusTopic -->|"entrega transicao"| cStatusIndexer
    cStatusIndexer -->|"indexa historico"| cElastic
```

### Component Inventory

| Component | Layer | Type | Responsibility |
| --- | --- | --- | --- |
| Controller REST | Entrada HTTP | Spring MVC controller | Validar e aceitar eventos HTTP, encaminhando-os para publicacao Kafka |
| Publicador Kafka | Entrada HTTP | Kafka producer | Publicar eventos HTTP no mesmo topico consumido pelo listener |
| Kafka listener | Consumo | Spring Kafka listener | Consumir eventos, validar campos obrigatorios e encaminhar o processamento |
| Servico de enriquecimento | Logica de negocio | Service | Consultar usuario, compor o documento plano e persistir em `contratacoes` |
| Cache Redis | Acesso a dados | Cache | Guardar usuario por hash do CPF, com TTL de duas horas |
| Repositorio de usuarios | Acesso a dados | MongoTemplate | Buscar por `document` na collection `usuarios` |
| Repositorio de contratacoes | Acesso a dados | MongoTemplate | Salvar documento plano em `contratacoes` com `eventId` como identificador |
| Publicador de status | Infraestrutura | Kafka producer | Publicar estado, tentativa e acao tomada no topico de status |
| Topico de status | Mensageria | Kafka topic | Desacoplar o processamento de eventos da indexacao de status |
| Indexador de status | Acesso a dados | Kafka consumer | Gravar cada transicao no indice Elasticsearch |
| Indice Elasticsearch | Observabilidade de processo | Search index | Manter historico por evento sem incluir o CPF completo |
| Collection MongoDB | Persistencia | Document collection | Armazenar os eventos enriquecidos |
