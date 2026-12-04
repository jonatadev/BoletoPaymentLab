---
title: Segurança e autenticação
description: Clientes Keycloak, validação de JWT, escopos por rota e verificações de segurança no GitHub.
---

O Spring Security funciona como OAuth2 Resource Server sem sessão.
O Keycloak local emite JWTs para o realm `boleto-lab`. A API verifica
assinatura, emissor, timestamps e a audiência padrão `boleto-api` com
chaves públicas JWKS. As rotas exigem escopos por operação.

A proteção CSRF do Spring Security permanece ativa na API e no MCP. O Resource
Server dispensa o token CSRF para requisições que apresentam um Bearer token no
cabeçalho `Authorization` e continua validando o JWT e seus escopos. Nos demais
pedidos de escrita, a proteção pode emitir um cookie `XSRF-TOKEN` sem criar
sessão HTTP. Esse cookie carrega apenas o token CSRF. Credenciais ausentes ou
inválidas continuam retornando `401`; um JWT sem o escopo exigido retorna `403`.

As permissões têm alcance sobre os dados sintéticos do laboratório. A
versão atual não modela isolamento de locatários nem propriedade por
cliente. A configuração local vincula a API e os serviços à interface de
loopback.

## Clientes de desenvolvimento

| Cliente OIDC | Escopos |
| --- | --- |
| `boleto-issuer` | `boletos:issue`, `boletos:read` |
| `boleto-reader` | `boletos:read`, `boletos:list` |
| `boleto-operator` | `boletos:pay`, `boletos:cancel`, `boletos:audit` |
| `boleto-metrics` | `ops:metrics` |
| `boleto-replay-operator` | `ops:kafka-replay` |

Para um realm já persistido, crie o escopo `ops:kafka-replay`, habilite sua
inclusão no token e vincule-o como escopo padrão de um cliente confidencial
`boleto-replay-operator` com conta de serviço. Vincule também
`bpl-audience`. O import do realm é usado em novas instalações.

Abra o console administrativo local do Keycloak, selecione o realm e
consulte a aba de credenciais do cliente. O arquivo de realm do projeto não
contém os segredos gerados. Em Postman, preencha o segredo apenas como valor
local, execute o pedido **Get token** e mantenha tokens e segredos fora das
exportações compartilhadas.

Para solicitar um token manualmente, use a concessão `client_credentials`
com formulário URL-encoded:

```http
POST /realms/boleto-lab/protocol/openid-connect/token HTTP/1.1
Host: 127.0.0.1:8180
Content-Type: application/x-www-form-urlencoded

grant_type=client_credentials&client_id=boleto-reader&client_secret=<segredo-local>
```

O cliente envia o `access_token` como `Authorization: Bearer <token-local>`.
Veja a tabela de escopos por rota em [API REST](../referencia/api.md).

## Emissor e JWKS no Keycloak

O emissor é o valor `iss` que o serviço deve aceitar no JWT. A URL
JWKS é o endereço que o serviço usa para obter as chaves públicas. No
Compose, o Keycloak anuncia o endereço acessível ao cliente no host. Os
contêineres podem buscar as chaves pela rede interna.

| Serviço | Emissor esperado | URL JWKS |
| --- | --- | --- |
| API no host | `http://127.0.0.1:8180/realms/boleto-lab` por padrão | Derivada do emissor ou definida em `BPL_OIDC_JWKS`. |
| API em contêiner com tokens do host | Issuer anunciado pelo Keycloak, configurado em `BPL_OIDC_ISSUER`. | `http://keycloak:8080/realms/boleto-lab/protocol/openid-connect/certs` em `BPL_OIDC_JWKS`. |
| MCP local no Compose | `http://127.0.0.1:8180/realms/boleto-lab`, com audiência `boleto-analytics-mcp`. | URL interna configurada em `MCP_AUTH_JWKS`. |

O serviço da API no Compose base define o emissor interno. Para usar
tokens emitidos em loopback no Postman, siga
[Iniciar a API em contêiner](../inicio/executar.md#iniciar-a-api-em-contêiner).
Se mudar a porta do Keycloak, consulte o issuer anunciado e ajuste
também o ambiente do Postman.

```powershell
$issuer = 'http://127.0.0.1:8180/realms/boleto-lab'
Invoke-RestMethod "$issuer/.well-known/openid-configuration" |
  Select-Object issuer, jwks_uri
```

Veja o [guia do MCP](./mcp-analytics.md) para Authorization Code com
PKCE e `analytics:read`, e o
[cenário S20](https://github.com/jonatadev/BoletoPaymentLab/blob/main/specs/usecases/UC-BPL-002-boleto-lifecycle.md)
para os critérios de autorização da API. Os
[testes de autorização](../inicio/testes.md) verificam o escopo de cada rota e os
tokens emitidos pelo realm versionado.

## Diagnosticar acesso

- `401 UNAUTHORIZED` indica JWT ausente ou inválido. Verifique emissor,
  audiência, expiração e a rota JWKS.
- `403 FORBIDDEN` indica que o JWT foi aceito, mas o cliente não tem a
  permissão pedida.
- As sondas de saúde retornam apenas status no ambiente local. Métricas
  exigem `ops:metrics`, e endpoints administrativos do Actuator ficam
  indisponíveis.

Use o Gitleaks no conteúdo candidato a versionamento. `.env` e
`application-local.yaml` permanecem ignorados. Os comandos de verificação
antes de commits e PRs estão no `README.md` do repositório.

## Fluxo de autenticação e autorização

O fluxo separa emissão do token, validação JWT e autorização por escopo. Veja a matriz de [rotas e escopos](../referencia/api.md).

```mermaid
sequenceDiagram
  accTitle: JWT no cliente e na API
  accDescr: O fluxo separa emissão do token, validação JWT e autorização por escopo.
  participant C as Cliente HTTP
  participant K as Keycloak
  participant A as Spring Security
  participant R as BoletoController
  C->>K: Token por client credentials
  K-->>C: JWT assinado
  C->>A: Requisição com Bearer JWT
  opt Chave pública necessária
    A->>K: Consultar JWKS do emissor
    K-->>A: Chaves públicas
  end
  alt Token ausente ou inválido
    A-->>C: 401 UNAUTHORIZED
  else Escopo insuficiente
    A-->>C: 403 FORBIDDEN
  else Autorizado
    A->>R: Encaminhar requisição
  end
```

## Segurança e qualidade no GitHub

O repositório usa cinco controles complementares:

- **Dependabot** abre PRs semanais para dependências Gradle, actions e imagens
  Docker. Atualizações major permanecem separadas e nunca sofrem merge
  automático.
- **CodeQL** analisa Java/Kotlin em `main`, PRs, execução semanal e manual.
  Achados aparecem em **Security > Code scanning** quando o recurso estiver
  habilitado no GitHub.
- **Gitleaks** verifica o intervalo de commits do PR e todo o histórico nos
  pushes de `main`; uma falha indica possível segredo e deve ser investigada,
  removida e rotacionada se for real.
- **OWASP Dependency-Check** procura vulnerabilidades conhecidas nas dependências
  Gradle em execução semanal e manual, fora dos PRs e pushes. Ao adicionar ou
  atualizar uma dependência, execute `make security-check`. Os achados são
  informativos; somente erros da análise reprovam o job.
- [SECURITY.md](https://github.com/jonatadev/BoletoPaymentLab/security/policy)
  explica como reportar vulnerabilidades de forma privada.

Para uma verificação local, instale o Gitleaks e execute
`gitleaks git --redact=100 --no-banner`. Não confirme um segredo real para
testar o scanner: use uma cadeia sintética descartável fora do índice Git.

Os mantenedores ainda precisam habilitar, nas configurações do repositório,
Dependabot alerts, Dependabot security updates, Code scanning e Private
Vulnerability Reporting. Regras de proteção de branch podem exigir os checks
**CodeQL Java/Kotlin analysis** e **Scan committed history**. A disponibilidade
de alguns recursos depende da visibilidade do repositório, plano e permissões
da organização.

## Triagem de dependências com DefectDojo

O Dependency-Check gera relatórios HTML, JSON e XML, que não guardam a decisão
tomada sobre cada achado. O DefectDojo, na edição open source, mantém esse
histórico. Ele é opcional e roda somente na sua máquina. Usa o mesmo servidor
PostgreSQL da aplicação, com banco e usuário próprios. O CI não envia dados para
ele.

```mermaid
flowchart LR
  accTitle: Importação do Dependency-Check no DefectDojo local
  accDescr: O relatório XML vem da análise local ou do artefato do CI. Um comando local o envia ao DefectDojo em 127.0.0.1, onde os achados são triados.
  L[make security-check] --> X[Relatório XML]
  C[Artefato do GitHub Actions] -->|download manual| X
  X --> I[make defectdojo-import]
  I -->|API com token| D[DefectDojo em 127.0.0.1:8088]
  D --> T[Triagem dos achados]
```

1. Preencha as variáveis `DD_*` do `.env.example` no arquivo `.env`, com valores
   aleatórios formados por letras e números. Acrescente `compose.defectdojo.yaml`
   a [`COMPOSE_FILE`](./docker.md#arquivos-e-perfis).
2. Execute `make defectdojo-up`. A primeira execução baixa as imagens e prepara o
   banco, o que pode levar vários minutos.
3. Entre em `http://127.0.0.1:8088`, crie uma chave da API v2 no menu do usuário e
   grave-a em `DEFECTDOJO_API_TOKEN`, no `.env`.
4. Execute `make security-check` e depois `make defectdojo-import`.
5. Ao terminar, execute `make defectdojo-down`. Ele para só o DefectDojo. Os dados
   permanecem no banco `defectdojo`.

Cada importação atualiza o mesmo teste: achados novos são abertos, e os que
saíram do relatório são fechados. Por isso, importe sempre o relatório completo
mais recente. Um achado não prova que a falha é explorável; registre a análise
antes de marcá-lo como falso positivo ou risco aceito.

A documentação do DefectDojo recomenda 8 GB de memória para um servidor. Com
menos, pare outros contêineres antes de iniciá-lo. O download do relatório do CI
está no [README](https://github.com/jonatadev/BoletoPaymentLab/blob/main/README.md),
e as decisões estão na
[especificação](https://github.com/jonatadev/BoletoPaymentLab/blob/main/specs/defectdojo-local.md).
