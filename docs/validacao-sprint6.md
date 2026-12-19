# Roteiro de Validação de Campo e Evidências — Sprint 6 (MVP)

Este documento concentra o roteiro de testes em **aparelhos Android reais**, o registro de falhas por prioridade e a decisão **Go / No-Go** antes de qualquer distribuição pública do MVP.

---

## 1. Como conectar um aparelho Android físico ao `:backend` na rede local

### Opção A — Via Wi-Fi local (para testar corrida/ciclismo sem cabo)
1. Descubra o IP IPv4 do seu computador na rede Wi-Fi (no PowerShell: `ipconfig` -> `Endereço IPv4`, ex.: `192.168.1.50`).
2. Libere a porta `8080/TCP` apenas para perfil **Rede Privada** no Firewall do Windows (se o celular não conseguir acessar `http://<IP>:8080/health` pelo navegador).
3. No arquivo `local.properties` (ignorado pelo Git), ajuste:
   ```properties
   backend.baseUrl=http://192.168.1.50:8080
   ```
4. Suba o backend conectado ao PostgreSQL 18:
   ```powershell
   $env:JAVA_HOME = "C:\Users\slime\.jdks\jbr-21.0.11"
   & "C:\Users\slime\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat" :backend:run --no-daemon "-Pkotlin.compiler.execution.strategy=in-process"
   ```
5. Instale o build `debug` no celular conectado via USB (`:app:installDebug`), desconecte o cabo e teste ao ar livre.

> **Importante:** builds **`release`** bloqueiam HTTP sem TLS (`app/src/main/res/xml/network_security_config.xml`). Para testar o build `release` conectado ao backend em produção/teste fechado, `backend.baseUrl` precisará apontar para uma URL **`https://...`** válida.

### Opção B — Via cabo USB (`adb reverse`, sem mexer no Firewall)
1. Conecte o celular com Depuração USB ativa e rode:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" reverse tcp:8080 tcp:8080
   ```
2. Em `local.properties`, use `backend.baseUrl=http://127.0.0.1:8080`.

---

## 2. Aparelhos Testados

| # | Modelo | Fabricante | Versão do Android | Build (`debug`/`release`) | Data |
|---|---|---|---|---|---|
| 1 | *(preencher)* | *(preencher)* | *(preencher)* | *(preencher)* | *(preencher)* |

---

## 3. Checklist Ponta a Ponta em Aparelho Real

### A. Personagem e Onboarding
- [ ] Instalação limpa abre criação de personagem sem crash.
- [ ] Validação de nome vazio, limite de 20 caracteres e quebra de linha funciona.
- [ ] Personagem (`Anão`, `Elfo`, `Orc` ou `Humano`) persiste após fechar e reabrir o app.
- [ ] "Já tem conta? Entrar e restaurar" restaura personagem, treinos e XP do servidor.

### B. Permissões e Interrupções
- [ ] Negar localização uma vez -> explicação clara e nova tentativa funcional.
- [ ] Conceder apenas localização aproximada (`COARSE`) -> app bloqueia início e orienta localização exata (`FINE`).
- [ ] Negar permanentemente -> botão abre as Configurações do app.
- [ ] Negar notificação (Android 13+) -> aviso exibido e gravação segue funcionando.
- [ ] Desligar GPS durante gravação -> aviso exibido sem crash; retoma ao religar.

### C. Corrida ao Ar Livre
- [ ] Corrida >= 10 min com tela bloqueada -> `ForegroundService` mantém gravação contínua.
- [ ] Pausa de 1–2 min com deslocamento -> tempo pausado não entra no tempo líquido e não gera linha reta falsa.
- [ ] Resumo exibe distância coerente, duração líquida, velocidades média/máxima, pace (>= 50 m) e percurso no mapa com Início/Fim.

### D. Ciclismo ao Ar Livre
- [ ] Pedalada >= 10 min -> percurso contínuo sem descarte indevido de pontos válidos.
- [ ] Resumo exibe métricas corretas e **não** exibe pace de corrida.
- [ ] Abrir resumo em **Modo Avião** -> fallback offline (`Canvas`) exibe percurso sem crash.

### E. Offline, Sincronização e Privacidade
- [ ] Treino gravado inteiro em **Modo Avião** persiste após reiniciar o aparelho e sincroniza ao reconectar sem duplicar.
- [ ] Botão **Política de privacidade** abre o resumo transparente na tela de Auth e na Home.
- [ ] Logout limpa dados locais do aparelho e revoga refresh token no servidor.
- [ ] Botão **Excluir conta e dados** exige confirmação, remove conta/treinos do PostgreSQL e limpa o aparelho.

### F. Progressão (XP, Níveis, Missões e Conquistas)
- [ ] Atividade elegível concede XP validado pelo servidor e atualiza barra de nível na Home.
- [ ] Reenvio/ressincronização não duplica XP.
- [ ] Atividade curta (< 3 min) fica salva com `0 XP` e justificativa clara.
- [ ] Missões semanais e conquistas (`first_run` / `first_ride`) atualizam após sync.

---

## 4. Registro de Falhas Encontradas

| ID | Prioridade (`P0`/`P1`/`P2`/`P3`) | Tela/Fluxo | Descrição e Passos para Reproduzir | Status |
|---|---|---|---|---|
| *(nenhuma registrada ainda)* | — | — | — | — |

---

## 5. Preparação de Assinatura `release` (Fora do Git)

Para gerar `.aab` / `.apk` `release` assinado localmente (sem nunca versionar chaves ou senhas), informe no `local.properties` (ou via variáveis de ambiente `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`):

```properties
backend.baseUrl=https://seu-backend-em-producao.exemplo.com
release.storeFile=C:\\caminho\\seguro\\one-release.jks
release.storePassword=...
release.keyAlias=...
release.keyPassword=...
```

Depois gere o bundle com:

```powershell
$env:JAVA_HOME = "C:\Users\slime\.jdks\jbr-21.0.11"
& "C:\Users\slime\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat" :app:bundleRelease :app:lintVitalRelease --no-daemon "-Pkotlin.compiler.execution.strategy=in-process"
```

---

## 6. Decisão Go / No-Go

- **Status atual:** **NO-GO (pendente de validação em aparelho Android físico e publicação HTTPS do backend para uso externo).**
- **Critério para mudar para GO:** todas as seções 3A–3F executadas em aparelho real com evidências, `0` falhas `P0` e `0` falhas `P1`.
