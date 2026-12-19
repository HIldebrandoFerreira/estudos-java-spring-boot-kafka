# Estudos Java Spring Boot

Projeto de estudo com Spring Boot para receber eventos de contratacao via HTTP ou Kafka, enriquecer os dados com usuarios do MongoDB, usar Redis como cache e registrar o processamento no Elasticsearch.

## Configurar a chave de criptografia

Antes de iniciar a aplicacao, configure `APP_ENCRYPTION_KEY_ID` com um identificador nao secreto e `APP_ENCRYPTION_KEY_BASE64` com uma chave aleatoria de 32 bytes codificada em Base64. A aplicacao usa AES-256-GCM e a mesma chave simetrica para cifrar e decifrar; ela falha ao iniciar se a chave estiver ausente ou invalida.

Em Kubernetes, mantenha `APP_ENCRYPTION_KEY_ID` no ConfigMap e `APP_ENCRYPTION_KEY_BASE64` no Secret. O deployment deve injetar cada valor usando `configMapKeyRef` e `secretKeyRef`, respectivamente. Nao armazene a chave em ConfigMap, no repositorio ou em logs; habilite criptografia de Secrets em repouso e limite o acesso por RBAC.

Para gerar uma chave local no PowerShell antes de iniciar com Docker Compose ou Maven:

```powershell
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$keyBytes = New-Object byte[] 32
$rng.GetBytes($keyBytes)
$rng.Dispose()
$env:APP_ENCRYPTION_KEY_BASE64 = [Convert]::ToBase64String($keyBytes)
$env:APP_ENCRYPTION_KEY_ID = "local-v1"
```

## Subir tudo com Docker

Na raiz do projeto:

```powershell
docker compose up --build
```

Para executar em segundo plano:

```powershell
docker compose up --build -d
```

A aplicação fica em `http://localhost:8080`. Serviços disponíveis no host:

| Serviço | Endereço |
| --- | --- |
| Kafka | `localhost:29092` |
| Redis | `localhost:6379` |
| MongoDB | `mongodb://localhost:27017/estudos` |
| Elasticsearch | `http://localhost:9200` |

## Enviar um evento

Envie um `POST` para `/api/v1/contratacoes`:

```json
{
  "document": "cpf_do_cliente",
  "notification-type": "renovação",
  "message": "renovação automatica de contratação do produto xxxx",
  "event-date": "2026-12-15"
}
```

A API responde `202 Accepted` depois que o evento e publicado no topico `contratacoes`, com um `eventId` para acompanhamento. Produtores Kafka podem publicar o mesmo JSON diretamente no topico; use um `eventId` estavel como chave da mensagem.

O documento do usuario na collection `usuarios` deve ter `document`, `nome`, `sobrenome`, `endereco` e `telefone`. O CPF e usado para a busca; o usuario encontrado e cacheado no Redis por duas horas. O evento e os dados do usuario sao gravados juntos, em campos planos, na collection `contratacoes`.

Antes de salvar em `contratacoes`, a aplicacao cifra `document`, `message`, `nome`, `sobrenome`, `endereco` e `telefone` com AES-256-GCM e nonce aleatorio. `eventId`, tipo/data do evento e os dados de status continuam legiveis. O indice do Elasticsearch contem somente status e metadados de processamento, sem dados pessoais. Documentos ja existentes e a collection de origem `usuarios` nao sao migrados por esta alteracao. O cache Redis e as mensagens Kafka tambem ficam fora desta criptografia.

Mantenha o mesmo identificador e a mesma chave para ler os dados cifrados existentes. A troca da chave sem recifrar os documentos torna esses dados ilegiveis; a migracao/rotacao de chaves deve ser feita antes de remover a chave antiga.

Para inserir um usuario de teste no MongoDB local:

```powershell
docker compose exec mongo mongosh estudos --eval 'db.usuarios.insertOne({document:"12345678900",nome:"Ana",sobrenome:"Silva",endereco:"Rua Exemplo, 10",telefone:"11999990000"})'
```

Falhas sao tratadas com retries Kafka e, apos o limite configurado, encaminhadas ao topico DLT. O topico `contratacoes-status` alimenta o indice `controle-processamento-contratacoes` com um registro por transicao (`SUCCESS`/`FAILED`, acao, tentativa e tipo do erro). As acoes incluem `PROCESSED`, `RETRY_QUEUED` e `SENT_TO_DLT`; o indice nao recebe o CPF completo.

O Compose usa volumes nomeados para persistir os dados. Para parar os containers, execute `docker compose down`. Para também remover os dados persistidos, execute `docker compose down -v`.

## Executar a aplicação fora do Docker

Suba somente a infraestrutura:

```powershell
docker compose up -d kafka redis mongo elasticsearch
```

Depois, na raiz do projeto, execute:

```powershell
.\mvnw.cmd spring-boot:run
```

As configuracoes locais padrao em `application.properties` apontam para as portas expostas no host. E possivel substitui-las com `KAFKA_BOOTSTRAP_SERVERS`, `REDIS_HOST`, `REDIS_PORT`, `MONGODB_URI` e `ELASTICSEARCH_URIS`. `CONTRATACOES_RETRY_ATTEMPTS` configura o total de tentativas (padrao: 3) e `CONTRATACOES_RETRY_DELAY_MS` o atraso entre tentativas (padrao: 1000 ms).

Este Compose e destinado a desenvolvimento e estudo local; Kafka, MongoDB, Redis e Elasticsearch nao habilitam autenticacao ou TLS. Nao use essa configuracao em producao.
