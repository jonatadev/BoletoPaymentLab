---
title: Kafka e Transactional Outbox
description: Contrato dos eventos Kafka, publicação pelo Outbox, retentativas, DLT e reprocessamento.
---

O tópico padrão é `boleto.lifecycle.v1`. A aplicação publica um registro
com o UUID do boleto como chave Kafka e uma **string JSON** serializada com
Jackson como valor. O perfil `platform` habilita publicação e consumo.
`BPL_EVENTS_ENABLED` permite sobrescrever essa opção. Mesmo com o envio
desabilitado, a alteração de domínio registra o Outbox.
O grupo `boleto-lab-educational` e o tópico são autorizados para
`svc-boleto-api`. Em execução de plataforma, o provisionamento cria
o tópico antes de iniciar os clientes. Veja o
[guia de segurança Kafka](../operacao/kafka-seguro.md).

## Contrato vigente

Os tipos são `BOLETO_ISSUED`, `BOLETO_PAID`, `BOLETO_EXPIRED` e
`BOLETO_CANCELED`. O evento tem a versão de contrato `version: 1`.
`aggregateVersion` é a versão do boleto e permite ordenar as mudanças
do mesmo agregado. O evento carrega identidade técnica e correlação,
sem valor, senha ou token.

```json
{
  "eventId": "91d3d7c7-e049-4760-8b07-fc85d62142c5",
  "eventType": "BOLETO_ISSUED",
  "aggregateId": "765af9bc-8430-49e5-9e79-6317fe26e8ed",
  "timestamp": "2026-11-21T14:00:00Z",
  "version": 1,
  "aggregateVersion": 0,
  "correlationId": "68c163576f864c19b8d5353fc107bbb7"
}
```

Avro e Schema Registry estão registrados no [roadmap](../roadmap.md)
como proposta. A [ADR de Avro](../decisoes/avro.md) descreve as decisões
ainda necessárias para migrar o formato.

## Processamento assíncrono

### Da emissão ao recibo do consumidor

O diagrama acompanha uma nova emissão pela API. A transação da emissão,
a transação do relay e a do consumidor usam o mesmo PostgreSQL. O serviço
de emissão, o relay e o consumidor educacional rodam na mesma aplicação
Spring Boot.

```mermaid
sequenceDiagram
  accTitle: Emissão de boleto, publicação no Kafka e deduplicação
  accDescr: A API confirma boleto, idempotência, auditoria e Outbox juntos. O relay publica o evento após o commit. O consumidor grava um recibo único antes de confirmar o offset.
  actor U as Cliente
  participant A as API e BoletoService
  participant P as PostgreSQL
  participant R as OutboxRelay
  participant K as Kafka
  participant C as BoletoEventConsumer

  U->>A: POST /api/v1/boletos com Idempotency-Key
  A->>P: Abrir transação de emissão
  A->>P: Gravar boleto, idempotência, auditoria e Outbox
  alt Emissão confirmada
    A->>P: COMMIT
    A-->>U: HTTP 201
  else Falha na transação
    A->>P: ROLLBACK
    A-->>U: Resposta de erro
    Note over P,R: O relay não encontra evento da emissão revertida
  end

  opt Há evento confirmado e pendente
    R->>P: Abrir transação e selecionar com FOR UPDATE SKIP LOCKED
    R->>K: Publicar JSON em boleto.lifecycle.v1
    Note over R,K: Chave Kafka = aggregateId
    par Transação do relay
      alt Confirmação recebida
        K-->>R: ACK
        R->>P: Registrar published_at e confirmar
      else Falha ou timeout
        R->>P: Atualizar tentativas e next_attempt_at e confirmar
      end
    and Consumo de um registro disponível no Kafka
      K->>C: Entregar evento
      C->>P: Inserir em processed_boleto_event com ON CONFLICT DO NOTHING
      alt eventId inédito
        P-->>C: Recibo inserido
      else eventId repetido
        P-->>C: Recibo existente
      end
      C->>P: Confirmar transação do consumidor
      C-->>K: Confirmar offset após sucesso
    end
  end
```

Veja também a [emissão idempotente](../arquitetura/idempotencia.md), o
[ADR 003](../decisoes/outbox.md) e os cenários
[S17 a S19 de UC-BPL-002](https://github.com/jonatadev/BoletoPaymentLab/blob/main/specs/usecases/UC-BPL-002-boleto-lifecycle.md).

O publicador processa um evento por transação e aplica o limite de até
quatro publicações por rodada. Uma falha adia a próxima tentativa com
backoff exponencial e jitter, limitado a um minuto. Eventos com versões
posteriores aguardam o evento anterior pendente do mesmo boleto.

O consumidor depende do registro no Kafka. Ele pode receber o evento antes
de o relé marcar a linha do Outbox como publicada. Um timeout também pode
deixar o relé sem confirmação mesmo que o broker tenha gravado o registro.
Uma queda entre o ACK Kafka e o commit do Outbox pode provocar nova entrega.
A garantia é *at-least-once*. O consumidor educacional usa
`processed_boleto_event` e trata um `eventId` já recebido como repetição.
O registro do recibo ocorre antes de a entrega ser considerada processada.

### Retry e dead-letter

Falhas transitórias e não classificadas permitem uma tentativa inicial e
até três retentativas com backoff exponencial de 1, 2 e 4 segundos.
Eventos JSON malformados, campos obrigatórios inválidos e contratos sem
suporte vão diretamente ao tópico `<topic>.dlt`.

O registro no DLT preserva a chave original e inclui o tópico, a partição,
o offset e a categoria da falha. O offset da origem só avança depois do ACK
do Kafka para o registro no DLT. Se a publicação no DLT falhar, três tentativas
são feitas com intervalos de 2 e 4 segundos; a partição afetada é pausada
após o limite e o operador deve autorizar a retomada.

O laboratório provisiona `boleto.lifecycle.v1.dlt` com três partições e
concede ao principal da aplicação apenas publicação nesse tópico.

O processamento Kafka pode propagar `traceparent`. Veja
[Observabilidade](../operacao/observabilidade.md) para seguir a correlação
entre HTTP, publicação e consumo.

## Reprocessamento manual da DLT

Um operador com o escopo `ops:kafka-replay` pode solicitar o replay de um
registro válido. A API lê o offset exato da DLT e valida origem, chave e
identidade contra a auditoria do boleto. O Kafka recebe o valor e a chave
originais. O consumidor continua deduplicando por `eventId`.
O log operacional `Dead-letter record published` informa a partição e o
offset na DLT para selecionar o registro, sem incluir o payload.

O PostgreSQL registra o pedido antes da publicação. Uma confirmação registrada
faz a repetição do mesmo pedido retornar o estado existente. Se a confirmação
ficar ambígua, uma nova tentativa com o mesmo UUID pode publicar outra vez.
O recibo continua único. Um novo envio à DLT pode carregar o UUID do replay
para correlação. O sistema mantém o registro original no tópico até a
retenção configurada.

Os contadores `bpl.kafka.replay.accepted`, `bpl.kafka.replay.confirmed` e
`bpl.kafka.replay.unconfirmed` distinguem pedidos persistidos, confirmações
registradas e tentativas registradas sem confirmação do broker.
`bpl.kafka.replay.rejected` conta as rejeições de emissão de replay que passam
pelo controlador. A confirmação de consumo é consultada pelo recibo.

Veja a [API operacional](./api.md#reprocessar-um-registro-do-tópico-de-falhas),
o [ADR 003](../decisoes/outbox.md) e os cenários de teste na
[especificação de replay](https://github.com/jonatadev/BoletoPaymentLab/blob/main/specs/kafka-dlt-manual-replay.md).

Em uma stack existente, reaplique o provisionamento Kafka com
`docker compose run --build --rm kafka-provision` para conceder a leitura
da DLT à aplicação. A autenticação do operador segue o
[guia de segurança](../operacao/seguranca.md).

## Ciclo do Transactional Outbox

A escolha do evento, a publicação e a atualização da linha ocorrem dentro
da transação do relé. Consulte o [ADR 003](../decisoes/outbox.md) e a
[emissão idempotente](../arquitetura/idempotencia.md#fluxo-de-emissão).

```mermaid
flowchart TD
  accTitle: Persistência e retentativas do Outbox
  accDescr: O relé retém o bloqueio da linha até o commit da confirmação ou do reagendamento.
  A["Mudança de estado"] --> B["Commit no PostgreSQL com auditoria e Outbox"]
  B --> C["Relay seleciona o próximo evento com SKIP LOCKED"]
  C --> D{"Kafka confirmou?"}
  D -->|"Sim"| E["Registrar published_at e confirmar"]
  D -->|"Falha ou timeout"| F["Reagendar com backoff e confirmar"]
  F -->|"Após next_attempt_at"| C
  E -->|"Commit concluído"| G["Evento deixa a fila de pendentes"]
```
