---
title: Roadmap
---

Os itens abaixo são propostas ou lacunas conhecidas. A API e os eventos
vigentes estão nas páginas de [API REST](./referencia/api.md) e
[Kafka e Outbox](./referencia/eventos.md).

## Próximos incrementos

| Ordem proposta | Incremento | Escopo e condição para avançar |
| --- | --- | --- |
| 1 | Reconciliação operacional do DLT | Retry, DLT e replay autorizado com auditoria durável estão implementados. Restam retenção operacional, recuperação de payload inválido e retomada autorizada de partições. |
| 2 | Evolução do contrato de eventos | Versionar o schema JSON atual e testar compatibilidade no CI com exemplos de eventos de versões suportadas. Tratar mudanças incompatíveis com uma estratégia de transição antes de adotar Avro ou Schema Registry. |
| 3 | Reconciliação assíncrona | Começar com uma verificação somente leitura de eventos publicados sem recibo de consumo, após uma janela de tolerância. Definir retenção e critérios de alerta. Uma reconciliação externa depende de uma fonte independente de dados simulados. |
| 4 | Resiliência de dependências | Revisar timeouts existentes e medir contenção. Avaliar limites de concorrência para PDF ou MCP se aparecer pressão de recursos. Avaliar circuit breaker para chamadas remotas com recuperação definida. |
| 5 | Limites de uso e isolamento entre tenants | Avaliar rate limiting por identidade autenticada e limites de consultas simultâneas antes de ampliar a exposição. A proposta de multi-tenancy requer identidade e fronteiras de acesso próprias, incluindo a idempotência. |
| 6 | Ledger educacional de partidas dobradas | Definir fatos contábeis simulados, contas, invariantes de débito e crédito e regras de estorno antes de modelar um livro-razão imutável. |

### Incremento de DLT implementado

O laboratório já aplica retentativas 1/2/4 segundos, validação sem retry,
roteamento para `boleto.lifecycle.v1.dlt` e pausa da partição após falha
terminal de publicação. A descrição vigente está em
[Kafka e Outbox](./referencia/eventos.md).

**PENDENTE:** retenção operacional, recuperação de payload inválido e
retomada autorizada de partições.

### Boleto no padrão do Banco do Brasil

Os cálculos do código de barras e da linha digitável e a geração de um PDF A4
de demonstração existem no código, sem endpoint. A API continua entregando
somente o PDF educacional descrito na [API REST](./referencia/api.md). O PDF de
demonstração traz sempre o aviso "SEM VALOR PARA PAGAMENTO — AMBIENTE DE TESTES".
O escopo está na [especificação do boleto](https://github.com/jonatadev/BoletoPaymentLab/blob/main/specs/bb-collection-slip/SPEC.md).

**PENDENTE:** aprovação do endpoint e do escopo de acesso, e conferência do PDF
impresso com leitor físico.

## Outras propostas e lacunas

| Item | Situação | Próxima decisão |
| --- | --- | --- |
| Apache Avro e Schema Registry | Proposta, sem implementação. | Escolher registro, compatibilidade e plano de transição a partir do JSON. Ver [ADR 005](./decisoes/avro.md). |
| Boleto com QR Code Pix (Bolecode) | Proposta simulada, sem especificação própria. | Definir a fonte para posição e tamanho do QR Code e o tipo de cobrança Pix. |
| Retenção de auditoria, Outbox e recibos | Retenção atual manual. | Definir prazos e critérios de arquivamento antes de automatizar. |
| Isolamento por cliente | Escopos atuais abrangem o laboratório. | Avaliar modelo de propriedade se o laboratório vier a ser compartilhado. |
| Kafka em produção | O laboratório usa CA local e um nó KRaft. | Definir CA e cofre corporativos, criptografia em repouso e disponibilidade. Veja [Segurança do Kafka](./operacao/kafka-seguro.md). |

O escopo permanece educacional. A documentação descreve boletos fictícios
e PDFs sem validade para pagamento.
