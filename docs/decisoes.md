# Decisões de Arquitetura e Produto — Fase 1 (Planning)

> **Objetivo da Sprint:** Entregar o fluxo inicial de criação de personagem no Android com regras de validação e textos das quatro raças definidos e testáveis, sem código de rastreamento de localização. *(Aprovado na Sprint 1 Review)*

---

## 1. As 7 decisões do plano

| # | Decisão | Definição / Suposição adotada | Status |
|---|---|---|---|
| 1 | **Raça tem atributo nesta versão?** | **Não.** Nesta versão, a escolha de raça é apenas narrativa/identitária (nome e descrição), sem modificadores numéricos de atributos, para simplificar o escopo da Sprint 1. | **Fechado** (confirmado: sem atributos) |
| 2 | **Único personagem ou múltiplos?** | **Único personagem** por conta/dispositivo nesta versão, reduzindo complexidade de listagem, troca de perfil e persistência inicial. | **Fechado** (aprovado na Sprint 1 Review) |
| 3 | **`minSdk 24`** | **Sim, `minSdk = 24` (Android 7.0 Nougat)** confirmado como piso de compatibilidade do projeto. | **Fechado** (aprovado na Sprint 1 Review) |
| 4 | **Nome do pacote definitivo** | **`one`** (informado pelo usuário). *Nota técnica Android:* o `applicationId`/pacote no Gradle exige ao menos dois segmentos separados por ponto (`com.one.app`). | **Fechado** (`com.one.app` aprovado na Sprint 1 Review) |
| 5 | **Limite de 20 caracteres (nome)** | **Sim, máximo de 20 caracteres** (e mínimo de 1 caractere após trim) para o nome do personagem. | **Fechado** (aprovado na Sprint 1 Review) |
| 6 | **Texto das quatro descrições** | **Definidos** para **Anão**, **Elfo**, **Humano** e **Orc** na seção 2 abaixo. | **Fechado** (aprovado na Sprint 1 Review) |
| 7 | **Criação obrigatória ou não?** | **Sim, criação obrigatória** no primeiro acesso antes de avançar para a tela principal do app. | **Fechado** (aprovado na Sprint 1 Review) |

---

## 2. Textos das quatro raças (aprovação de Produto)

> [!NOTE]
> Textos aprovados na Sprint 1 Review para **Anão**, **Elfo**, **Humano** e **Orc**.

| Raça | Nome | Descrição | Status |
|---|---|---|---|
| Raça 1 | **Anão** | Baixo e largo, feito de músculo e teimosia. Pele espessa, barba trançada com anéis de metal que marcam feitos e linhagem, mãos calejadas de martelo e forja. Vive em cidades escavadas na pedra, onde o eco substitui o céu. Valoriza mais a palavra dada do que qualquer contrato escrito: um anão que promete, cumpre, nem que leve três gerações. Enxerga no escuro, resiste a veneno e magia, e não recua de uma briga quando o assunto é o clã. Em troca, demora a perdoar, desconfia do novo e carrega rancores como quem carrega ouro — com cuidado e para sempre. | **Aprovado** (Sprint 1 Review) |
| Raça 2 | **Elfo** | Esguio, alto, orelhas longas e olhos que parecem guardar luz de outra estação. Vive séculos, e isso muda tudo: pensa em décadas como humanos pensam em semanas, o que o torna paciente até demais. Domina arco, magia e leitura de silêncios. Suas cidades crescem dentro das árvores, sem cortar nada, e seus conselhos duram mais que os reinos que os pedem. O lado difícil é o distanciamento: um elfo pode tratar uma tragédia humana como um episódio curioso, e essa frieza machuca mais que qualquer flecha. | **Aprovado** (Sprint 1 Review) |
| Raça 3 | **Humano** | Vive pouco e por isso tenta tudo. Sem habilidade natural que se destaque, compensa com adaptação: aprende qualquer ofício, negocia com qualquer povo e prospera onde anão, elfo e orc desistiriam. Funda cidades, quebra acordos antigos, inventa máquinas e esquece lendas. É a raça que mais muda o mundo, para o bem e para o mal. O preço é a pressa — decisões tomadas em uma vida curta raramente consideram as consequências da próxima geração. | **Aprovado** (Sprint 1 Review) |
| Raça 4 | **Orc** | Alto, ombros largos, presas visíveis e pele em tons de verde, cinza ou ferrugem. Corpo feito para resistir: cicatriza rápido, aguenta frio, fome e dor que derrubariam qualquer outro. A fama de bárbaro é meia verdade — a organização em clãs é rígida, com hierarquia por competência e não por sangue. Respeita força, mas força de caráter também conta. Quando um orc se alia, vira muralha; quando se ofende, vira guerra. A dificuldade está no excesso: intensidade em tudo, inclusive na hora errada. | **Aprovado** (Sprint 1 Review) |

---

## 3. Backlog — Spike de rastreamento de localização (Sprint 2)

- **Decisão:** **Não implementar** rastreamento de localização na Sprint 1; reservar como **spike técnico na Sprint 2** no backlog.
- **Porquê:**
  1. O rastreamento de localização envolve permissões em tempo de execução (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`), comportamento em segundo plano, consumo de bateria e integração com provedores de GPS, o que adiciona risco técnico alto logo no início.
  2. Manter a Sprint 1 focada exclusivamente na criação de personagem e regras de negócio garante um entregável fechado, testável e sem dependências externas de hardware/sensores.
  3. O spike na Sprint 2 permitirá avaliar precisão, frequência de atualização e impacto em bateria antes de acoplar localização à experiência do personagem.

---

## 4. Checkpoint da Sprint 1

- [x] Sete decisões registradas e fechadas em `docs/decisoes.md` após Sprint 1 Review.
- [x] Textos das 4 raças (`Anão`, `Elfo`, `Humano`, `Orc`) aprovados na Sprint 1 Review.
- [x] Spike de rastreamento de localização reservado para a Sprint 2 com justificativa registrada.
- [x] Objetivo da sprint implementado e validado com build, lint (`0` erros), `18/18` testes unitários e `6/6` testes instrumentados no emulador.
- [x] `.gitignore` de Android criado na raiz do repositório.
- [x] Repositório Git inicializado na branch `main` (`C:\Program Files\Git\cmd\git.exe`).

---

## 5. Decisões — Sprint 2 (Gravação de Atividades por GPS)

> **Objetivo da Sprint 2:** Implementar o fluxo básico de gravação de corrida e ciclismo por GPS com permissões de localização, `ForegroundService`, Room v2 (migração `1 -> 2`) e `WorkManager`, sem cálculos ou regras de XP. *(Aprovado na Sprint 2 Review)*

| # | Decisão | Definição adotada | Status |
|---|---|---|---|
| 1 | **Provedor de localização** | **`FusedLocationProviderClient`** (`play-services-location`, gratuito) encapsulado atrás da interface `ActivityLocationSource` para facilitar troca/fallback futuro por `LocationManager` se necessário. | **Fechado** (aprovado na Sprint 2 Review) |
| 2 | **Permissão aproximada (`COARSE`)** | **Bloqueia início da gravação** e orienta o usuário a conceder `ACCESS_FINE_LOCATION` (exata), evitando registro impreciso silencioso. | **Fechado** (aprovado na Sprint 2 Review) |
| 3 | **Pausa automática (auto-pause)** | **Não implementada** na Sprint 2; pausa e retomada são exclusivamente manuais. | **Fechado** (aprovado na Sprint 2 Review) |
| 4 | **Critérios iniciais de filtro GPS** | Limiar `accuracy <= 30 m`, deslocamento mínimo `>= 1 m`, velocidade máxima plausível `13 m/s` (corrida) e `28 m/s` (ciclismo), timeout de sinal perdido em `15 s`. | **Fechado** (aprovado na Sprint 2 Review — calibrar após teste em aparelho real) |
| 5 | **Escopo do `WorkManager`** | Usado para consolidação assíncrona de distância pós-encerramento (`ActivityFinalizationWorker`) e recuperação de sessão interrompida após morte de processo (`RecoverInterruptedActivityWorker`); coleta contínua ocorre no `ActivityTrackingService` (`foregroundServiceType="location"`). | **Fechado** (aprovado na Sprint 2 Review) |
| 6 | **Atividades curtas/sem pontos** | Ao confirmar encerramento, a sessão é salva como `COMPLETED` (exibindo resumo com `0.00 km` se não houve deslocamento), sem fluxo extra de descarte nesta sprint. | **Fechado** (aprovado na Sprint 2 Review) |
| 7 | **Cálculos e regras de XP** | **Fora de escopo** da Sprint 2 (nenhum cálculo de XP implementado). | **Fechado** |

### Checkpoint da Sprint 2

- [x] Sete decisões da Sprint 2 registradas e fechadas em `docs/decisoes.md` após Sprint 2 Review.
- [x] Fluxo de Corrida e Ciclismo (iniciar, pausar, retomar, encerrar com confirmação e resumo sem XP) implementado com `ForegroundService`, Room v2 (`MIGRATION_1_2`) e `WorkManager`.
- [x] Build (`assembleDebug`), `lintDebug` (`0` erros), `32/32` testes unitários e `10/10` testes instrumentados (incluindo migração Room `1 -> 2`) aprovados no emulador `Medium_Phone_API_37.0`.
- [x] Mudanças versionadas no Git na branch `main`.
- [ ] Checklist de campo executado em aparelho Android físico *(pendente de execução em dispositivo real antes de acoplar XP/progressão).*

---

## 6. Decisões — Sprint 3 (Métricas, Percurso e Armazenamento Local)

> **Objetivo da Sprint 3:** Exibir o resumo completo de uma atividade (distância, duração líquida, velocidade média, velocidade máxima e pace para corrida), apresentar o percurso segmentado no mapa e salvar todos os dados localmente no Room v3 (`MIGRATION_2_3`). *(Aprovado na Sprint 3 Review)*

| # | Decisão | Definição adotada | Status |
|---|---|---|---|
| 1 | **Provedor de mapas** | **`osmdroid` (`OpenStreetMap`, gratuito e sem chave de API)** encapsulado em `RouteMapView` com cache em `cacheDir`, atribuição `© OpenStreetMap contributors` e **fallback vetorial local (`Canvas`)** quando o dispositivo está sem internet. | **Fechado** (aprovado na Sprint 3 Review) |
| 2 | **Métricas sem dados GPS suficientes** | Exibir `-- km/h` (velocidade média/máxima indisponível) e `-- /km` (pace indisponível), evitando `NaN`/`Infinity` ou zeros enganosos. | **Fechado** (aprovado na Sprint 3 Review) |
| 3 | **Distância mínima para pace na corrida** | Piso de **`50 m`** (`MIN_PACE_DISTANCE_METERS`) para exibir pace médio em corrida; abaixo disso exibe `-- /km`. Pace não é exibido em ciclismo. | **Fechado** (aprovado na Sprint 3 Review) |
| 4 | **Fallback do mapa sem internet** | Em modo offline, renderizar os segmentos salvos no Room sobre grade neutra vetorial local com marcadores de início/fim e aviso discreto de modo offline. | **Fechado** (aprovado na Sprint 3 Review) |
| 5 | **Histórico na Home** | Listar todos os treinos concluídos salvos localmente como cards clicáveis que abrem `ActivitySummaryScreen` offline. | **Fechado** (aprovado na Sprint 3 Review) |
| 6 | **Schema local Room v3** | Migração explícita `MIGRATION_2_3` adicionando `averageSpeedMps`, `maxSpeedMps`, `averagePaceSecondsPerKm` e `validPointCount` em `activity_sessions`, com recálculo retroativo automático para sessões migradas da Sprint 2. | **Fechado** (aprovado na Sprint 3 Review) |

### Checkpoint da Sprint 3

- [x] Seis decisões da Sprint 3 registradas e fechadas em `docs/decisoes.md` após Sprint 3 Review.
- [x] Cálculo e exibição de distância, duração líquida, velocidade média, velocidade máxima e pace (exclusivo de corrida) implementados e persistidos no Room v3 (`MIGRATION_2_3` + `3.json`).
- [x] Visualização de percurso no mapa (`osmdroid` online + fallback vetorial local offline) e histórico clicável na Home implementados.
- [x] Build (`assembleDebug`), `lintDebug` (`0` erros), `40/40` testes unitários e `14/14` testes instrumentados (incluindo migrações Room `1 -> 3` e `2 -> 3` e fluxos offline) aprovados no emulador `Medium_Phone_API_37.0`.
- [x] Mudanças versionadas no Git na branch `main`.
- [ ] Validação prática em aparelho Android físico em modo avião/campo *(pendente junto ao teste de campo da Sprint 2).*

---

## 7. Decisões — Sprint 4 (Backend Supabase + PostGIS e Sincronização Offline-First)

> **Objetivo da Sprint 4:** Implementar persistência remota no Supabase (PostgreSQL + PostGIS + RLS) e sincronização offline-first confiável entre Room v4 (`MIGRATION_3_4`) e backend via `WorkManager`, sem cálculos de XP e sem expor credenciais secretas.

| # | Decisão | Definição adotada | Status |
|---|---|---|---|
| 1 | **Projeto Supabase** | Criado projeto **`one-app`** (`hbuyrgakzaajgjdhunmc`, região `sa-east-1`) na organização `slimerthesliver-hub's Org`, com `SUPABASE_URL` e chave pública `sb_publishable_...` carregados via `local.properties` (ignorado pelo Git) no `BuildConfig`. | **Fechado** (aprovado pelo usuário) |
| 2 | **Autenticação** | **E-mail e senha** via Supabase Auth (`/auth/v1`), com tokens criptografados localmente via **Android Keystore (AES-256-GCM)** e `android:allowBackup="false"` em `AndroidManifest.xml`. | **Fechado** (aprovado pelo usuário) |
| 3 | **Armazenamento do percurso (PostGIS)** | Geometria `route_geom` (`extensions.geography(MultiLineString, 4326)`) em `public.activities` **+** tabela detalhada `public.activity_track_points` (`location` `geography(Point, 4326)` gerada, `segment_index`, `point_index`, `recorded_at`, `accuracy_m`, `speed_mps`), gravados atomicamente via RPC `SECURITY INVOKER` (`sync_activity_with_points`). | **Fechado** (aprovado pelo usuário) |
| 4 | **Vínculo de dados pré-login e logout** | No login, dados locais sem `userId` são vinculados à conta e enviados; em conflito de personagem, o **personagem remoto prevalece**. No logout, tokens e dados locais do Room (`characters`, `activity_sessions`, `track_points`) são limpos. | **Fechado** (aprovado pelo usuário) |
| 5 | **Idempotência e fila offline-first** | Room evoluído para `version = 4` (`MIGRATION_3_4`) com `clientId` (UUID v4), `syncStatus`, `retryCount`, `lastSyncAttemptMillis`, `lastSyncError` e índice único em `clientId`, combinado com `UNIQUE (user_id, client_id)` / `UNIQUE (activity_id, point_index)` no PostgreSQL e `SyncWorker` com `NetworkType.CONNECTED` e backoff exponencial. | **Fechado** (implementado e validado) |
| 6 | **Proteção de dados e zero XP** | RLS ativo em 100% das tabelas (`TO authenticated`, `(select auth.uid()) = user_id`), `anon` revogado, zero `service_role` no app, zero coordenadas/tokens em logs e nenhum cálculo de XP nesta sprint. | **Fechado** |

### Checkpoint da Sprint 4

- [x] Projeto Supabase `one-app` (`hbuyrgakzaajgjdhunmc`, `sa-east-1`) provisionado com migração PostGIS + RLS aplicada e versionada em `supabase/migrations/20261217000001_sprint4_backend_sync.sql`.
- [x] `get_advisors(security)` com `0` alertas; isolamento RLS entre usuários e idempotência da RPC `sync_activity_with_points` validados no PostgreSQL.
- [x] Room evoluído para v4 (`MIGRATION_3_4` + `4.json`), Auth e-mail/senha com Android Keystore AES-256-GCM, `allowBackup=false`, `SyncOrchestrator`, `SyncWorker` e telas de Conta/Sync implementados sem XP e sem credenciais no repositório.
- [x] Build (`assembleDebug`), `lintDebug` (`0` erros), `52/52` testes unitários e `17/17` testes instrumentados aprovados no emulador `Medium_Phone_API_37.0`.
- [x] Mudanças versionadas no Git na branch `main` (com `local.properties` mantido fora do repositório).
- [ ] Validação prática de reconexão offline/online em aparelho físico *(pendente junto ao teste de campo das Sprints 2–3).*

---

## 8. Decisões — Sprint 5 (XP, Níveis, Missões e Conquistas)

> **Objetivo da Sprint 5:** Implementar a primeira versão da progressão RPG conectada às atividades de corrida e ciclismo, com concessão de XP validada exclusivamente no backend (Supabase/PostgreSQL), níveis, missões semanais e conquistas com cache offline no Room v5.

| # | Decisão | Definição adotada | Status |
|---|---|---|---|
| 1 | **Regras de XP por atividade** | Elegibilidade: `>= 3 min`, `>= 200 m`, `>= 5` pontos válidos, velocidade plausível e sem sobreposição temporal. Fórmula: `2 XP/min` ativo + `20 XP/km` (corrida) / `8 XP/km` (ciclismo) + `+25 XP` no 1º treino elegível do dia, com **teto saudável de `250 XP/dia`** em atividades. **Zero bônus por raça e zero bônus por velocidade máxima.** | **Fechado** (aprovado para Sprint 5) |
| 2 | **Curva de níveis, missões e conquistas** | Nível `N -> N+1` exige `100 + (N - 1) * 50` XP. 3 missões semanais (`Passos Constantes +60 XP`, `Estrada do Viajante +50 XP`, `Tempo em Marcha +50 XP`) e 5 conquistas permanentes **com bônus único de XP fora do teto diário** (`Primeira Corrida +30`, `Primeira Pedalada +30`, `Explorador Versátil +40`, `Ritmo Firme +40`, `Marco das 10 Léguas +75`). | **Fechado** (aprovado pelo usuário) |
| 3 | **Fuso horário e janela retroativa** | Corte de dia e semana calculado no backend usando o **fuso do aparelho (`p_tz_offset_minutes`)** com janela máxima de retroatividade de **`7 dias`** (e rejeição de datas futuras `> 15 min`). | **Fechado** (aprovado pelo usuário) |
| 4 | **Corte de vigência** | **Somente atividades concluídas a partir da Sprint 5** (`ended_at >= private.progression_config.effective_at`) concedem XP; treinos anteriores recebem `PRE_PROGRESSION_ACTIVITY` (`0 XP`). | **Fechado** (aprovado pelo usuário) |
| 5 | **Autoridade no backend e segurança** | Tabelas de progressão (`character_progression`, `xp_ledger`, `user_quests`, `user_achievements`) com `SELECT` somente via RLS para `authenticated` e zero permissão de escrita direta; mutações executadas exclusivamente por `public.process_activity_progression` (`SECURITY INVOKER`) delegando a `private.award_progression_for_activity` (`SECURITY DEFINER` em schema privado), com `UNIQUE (user_id, source_type, source_id)` e lock `FOR UPDATE`. | **Fechado** (`0` alertas em `get_advisors(security)`) |
| 6 | **Cache local Room v5** | `MIGRATION_4_5` adiciona colunas de XP validado em `activity_sessions` e tabelas `character_progression_local`, `user_quests_local` e `user_achievements_local`; atividades offline exibem *"XP aguardando validação na sincronização"* até confirmação do backend. | **Fechado** |

### Checkpoint da Sprint 5

- [x] Migração de progressão (XP, níveis, 3 missões semanais e 5 conquistas com bônus de XP) aplicada no Supabase (`one-app`) e versionada em `supabase/migrations/20261217000002_sprint5_progression_xp_quests_achievements.sql`.
- [x] `get_advisors(security)` com `0` alertas; testes SQL validaram equidade entre raças, idempotência, teto de `250 XP/dia`, bloqueio de sobreposição/duração mínima/pré-Sprint 5 e negação de escrita direta via RLS.
- [x] Room evoluído para v5 (`MIGRATION_4_5` + `5.json`), integração de RPC/pull no `SyncOrchestrator`, barra de nível/XP na Home, card de XP no Resumo e tela de Missões e Conquistas implementados.
- [x] Build (`assembleDebug`), `lintDebug` (`0` erros), `56/56` testes unitários e `20/20` testes instrumentados aprovados no emulador `Medium_Phone_API_37.0`.
- [x] Mudanças versionadas no Git na branch `main`.
- [ ] Validação prática em aparelho Android físico *(pendente junto ao teste de campo das Sprints 2–4).*

---

## 9. Migração de Backend — PostgreSQL Próprio + API HTTP Ktor (`:backend`)

Para substituir a dependência do Supabase mantendo todas as regras das Sprints 1–5 e a arquitetura offline-first:

- **Módulo `:backend` (Kotlin JVM 17 + Ktor + HikariCP + PostgreSQL JDBC):**
  - Substitui Supabase Auth, PostgREST e RPCs por uma API REST própria (`/health`, `/api/v1/auth/*`, `/api/v1/character`, `/api/v1/activities/sync`, `/api/v1/activities`, `/api/v1/activities/{clientId}/progression`, `/api/v1/progression`).
  - O aplicativo Android **nunca** se conecta diretamente à porta `5432` do PostgreSQL; toda comunicação passa pela API HTTP com JWT HS256 e refresh token opaco com rotação e revogação persistida em SHA-256.
  - Senhas são armazenadas apenas como hash `PBKDF2WithHmacSHA256` (120.000 iterações + salt aleatório de 16 bytes + verificação em tempo constante).
- **Esquema PostgreSQL compatível com e sem PostGIS (`backend/src/main/resources/db/migration/V1__initial_schema.sql`):**
  - Executa automaticamente no startup do `:backend` contra PostgreSQL puro (como o PostgreSQL 18 instalado localmente) sem exigir a extensão PostGIS.
  - Quando a extensão `postgis` estiver instalada no servidor PostgreSQL (por exemplo via `docker-compose.yml` com `postgis/postgis:16-3.4`), o script ativa automaticamente a coluna `activities.route_geom` e o índice espacial `GIST`.
- **Migração limpa no cliente Android (`:app`):**
  - `SupabaseConfig`, `SupabaseAuthRepository` e `SupabaseRemoteSyncDataSource` substituídos por `BackendConfig`, `BackendAuthRepository` e `BackendRemoteSyncDataSource`.
  - Contratos de domínio (`AuthRepository`, `RemoteSyncDataSource`), Room v5, `SyncOrchestrator`, `SyncWorker` e todas as telas Compose permanecem preservados sem quebra.
  - `local.properties` (ignorado pelo Git) injeta apenas `backend.baseUrl` (ex.: `http://10.0.2.2:8080` para o emulador Android).
  - `app/src/debug/res/xml/network_security_config.xml` libera HTTP local exclusivamente para `10.0.2.2`, `localhost` e `127.0.0.1` em builds `debug`; builds `release` permanecem estritamente HTTPS.
- **Segredos e credenciais:**
  - Nenhuma senha de banco (`DATABASE_PASSWORD`) ou chave de assinatura (`JWT_SECRET`) é gravada no código ou no Git; tudo é injetado por variáveis de ambiente no `:backend` (modelo documentado em `backend/.env.example`).

---

## 10. Sprint 6 — Privacidade, Exclusão de Conta e Endurecimento de `release`

- **Exclusão permanente de conta e dados (`DELETE /api/v1/account`):**
  - Endpoint autenticado no `:backend` remove o usuário em cascata no PostgreSQL (`users`, `refresh_tokens`, `characters`, `activities`, `activity_track_points`, `character_progression`, `xp_ledger`, `user_quests`, `user_achievements`).
  - No app Android, o card de conta na `HomeScreen` expõe a ação **Excluir conta e dados** com diálogo de confirmação explícita; após sucesso remoto, limpa Keystore e Room e redireciona para criação de personagem.
- **Transparência de privacidade no app (`PrivacyPolicyDialog`):**
  - Acessível tanto na tela de `Auth` quanto na `Home`, detalhando dados coletados, uso exclusivo de GPS durante gravações ativas com notificação, criptografia de sessão, fallback offline e exclusão de dados.
- **Endurecimento de build `release` e testes locais em `debug`:**
  - `app/src/main/res/xml/network_security_config.xml` bloqueia HTTP sem TLS em `release` desde `minSdk 24` (`cleartextTrafficPermitted="false"`).
  - `app/src/debug/res/xml/network_security_config.xml` libera HTTP apenas em builds `debug` para teste em rede local Wi-Fi, `adb reverse` e emulador.
  - `app/build.gradle.kts` habilita `isMinifyEnabled = true` e `isShrinkResources = true` em `release`, com regras R8 em `app/proguard-rules.pro` e assinatura `release` opcional via `local.properties` / variáveis de ambiente (fora do Git).
- **Roteiro de validação de campo:** documentado em `docs/validacao-sprint6.md`.

### Checkpoint da Sprint 6

- [x] `DELETE /api/v1/account` implementado e testado no `:backend` (com cascade SQL no PostgreSQL).
- [x] Fluxo de exclusão de conta e resumo de Política de Privacidade implementados no `:app` com testes unitários.
- [x] Hardening `release` (R8/ProGuard, `isShrinkResources`, HTTPS-only desde API 24 e assinatura externa opcional) e guia de evidências (`docs/validacao-sprint6.md`) concluídos.
- [ ] Execução do checklist ponta a ponta em aparelho Android físico (corrida, ciclismo, GPS com tela bloqueada, modo avião e sync em rede local/HTTPS).
- [ ] Publicação do backend em URL HTTPS + geração do `.aab` assinado para distribuição inicial (Teste Interno/Fechado).

---

## 11. Sistema de Reinos Competitivos, Ranking Top 15 e Domínio Semanal

- **Criação a partir de atividade sincronizada:** qualquer usuário autenticado pode fundar até `5` Reinos a partir de atividades sincronizadas elegíveis (`>= 300 m`, `>= 5` pontos GPS e velocidade plausível), com aviso explícito de privacidade informando que a rota do reino ficará visível para outros jogadores.
- **Validação espacial de rota no servidor (`KingdomRules.kt`):**
  - A rota do reino é reduzida a até `60` checkpoints ordenados (`kingdom_route_points`).
  - A cada sincronização de atividade (`POST /api/v1/activities/sync`), o servidor compara a trilha GPS contra os reinos da mesma modalidade em ordem (início -> `>= 80%` checkpoints -> fim dentro do corredor de `50 m`, com validação anti-trapaça de velocidade plausível), sem exigir PostGIS.
  - Cada jogador mantém seu melhor tempo pessoal (`kingdom_attempts`); o ranking exibe o **Top 15** ordenado pelo menor tempo e o **1º colocado** assume automaticamente como **Mestre do Reino**.
- **Tributo semanal automático e idempotente (`kingdom_weekly_tributes` + `xp_ledger`):**
  - Cada reino sob domínio do usuário rende **`+40 XP` por semana**, com teto saudável de até **`5` reinos pontuáveis (`200 XP/semana`)**.
  - Entregue automaticamente e de forma idempotente ao consultar Reinos ou Progressão na semana (`UNIQUE (user_id, kingdom_id, week_start)`), já contendo o campo `cosmetic_reward_code` preparado para futuros itens estéticos.
- **Interface no Android:** telas dedicadas `KingdomsScreen` e `KingdomDetailScreen` (com mapa interativo + tela cheia e ranking Top 15), card de acesso na `HomeScreen` e atalho direto **"Criar Reino com esta rota"** no `ActivitySummaryScreen`.
