# Decisões de Arquitetura e Produto — Fase 1 (Planning)

> **Objetivo da Sprint:** Entregar o fluxo inicial de criação de personagem no Android com regras de validação e textos das quatro raças definidos e testáveis, sem código de rastreamento de localização. *(Suposição inicial — revisar na review)*

---

## 1. As 7 decisões do plano

| # | Decisão | Definição / Suposição adotada | Status |
|---|---|---|---|
| 1 | **Raça tem atributo nesta versão?** | **Não.** Nesta versão, a escolha de raça é apenas narrativa/identitária (nome e descrição), sem modificadores numéricos de atributos, para simplificar o escopo da Sprint 1. | **Fechado** (confirmado: sem atributos) |
| 2 | **Único personagem ou múltiplos?** | **Único personagem** por conta/dispositivo nesta versão, reduzindo complexidade de listagem, troca de perfil e persistência inicial. | Suposição — **revisar na review** |
| 3 | **`minSdk 24`** | **Sim, `minSdk = 24` (Android 7.0 Nougat)** confirmado como piso de compatibilidade do projeto. | Suposição — **revisar na review** |
| 4 | **Nome do pacote definitivo** | **`one`** (informado pelo usuário). *Nota técnica Android:* o `applicationId`/pacote no Gradle exige ao menos dois segmentos separados por ponto (ex.: `com.one.app`). | Definido (`one`) — confirmar formato com prefixo (**revisar na review**) |
| 5 | **Limite de 20 caracteres (nome)** | **Sim, máximo de 20 caracteres** (e mínimo de 1 caractere após trim) para o nome do personagem. | Suposição — **revisar na review** |
| 6 | **Texto das quatro descrições** | **Definidos** para **Anão**, **Elfo**, **Humano** e **Orc** na seção 2 abaixo. | Definido — confirmar aprovação de Produto (**revisar na review**) |
| 7 | **Criação obrigatória ou não?** | **Sim, criação obrigatória** no primeiro acesso antes de avançar para a tela principal do app. | Suposição — **revisar na review** |

---

## 2. Textos das quatro raças (aprovação de Produto)

> [!NOTE]
> Textos base registrados para **Anão**, **Elfo**, **Humano** e **Orc**. Caso ainda dependam de validação formal do responsável de produto, confirmar antes da review para evitar quebra nos testes de texto.

| Raça | Nome | Descrição | Status |
|---|---|---|---|
| Raça 1 | **Anão** | Baixo e largo, feito de músculo e teimosia. Pele espessa, barba trançada com anéis de metal que marcam feitos e linhagem, mãos calejadas de martelo e forja. Vive em cidades escavadas na pedra, onde o eco substitui o céu. Valoriza mais a palavra dada do que qualquer contrato escrito: um anão que promete, cumpre, nem que leve três gerações. Enxerga no escuro, resiste a veneno e magia, e não recua de uma briga quando o assunto é o clã. Em troca, demora a perdoar, desconfia do novo e carrega rancores como quem carrega ouro — com cuidado e para sempre. | Registrado — confirmar aprovação de Produto (**revisar na review**) |
| Raça 2 | **Elfo** | Esguio, alto, orelhas longas e olhos que parecem guardar luz de outra estação. Vive séculos, e isso muda tudo: pensa em décadas como humanos pensam em semanas, o que o torna paciente até demais. Domina arco, magia e leitura de silêncios. Suas cidades crescem dentro das árvores, sem cortar nada, e seus conselhos duram mais que os reinos que os pedem. O lado difícil é o distanciamento: um elfo pode tratar uma tragédia humana como um episódio curioso, e essa frieza machuca mais que qualquer flecha. | Registrado — confirmar aprovação de Produto (**revisar na review**) |
| Raça 3 | **Humano** | Vive pouco e por isso tenta tudo. Sem habilidade natural que se destaque, compensa com adaptação: aprende qualquer ofício, negocia com qualquer povo e prospera onde anão, elfo e orc desistiriam. Funda cidades, quebra acordos antigos, inventa máquinas e esquece lendas. É a raça que mais muda o mundo, para o bem e para o mal. O preço é a pressa — decisões tomadas em uma vida curta raramente consideram as consequências da próxima geração. | Registrado — confirmar aprovação de Produto (**revisar na review**) |
| Raça 4 | **Orc** | Alto, ombros largos, presas visíveis e pele em tons de verde, cinza ou ferrugem. Corpo feito para resistir: cicatriza rápido, aguenta frio, fome e dor que derrubariam qualquer outro. A fama de bárbaro é meia verdade — a organização em clãs é rígida, com hierarquia por competência e não por sangue. Respeita força, mas força de caráter também conta. Quando um orc se alia, vira muralha; quando se ofende, vira guerra. A dificuldade está no excesso: intensidade em tudo, inclusive na hora errada. | Registrado — confirmar aprovação de Produto (**revisar na review**) |

---

## 3. Backlog — Spike de rastreamento de localização (Sprint 2)

- **Decisão:** **Não implementar** rastreamento de localização na Sprint 1; reservar como **spike técnico na Sprint 2** no backlog.
- **Porquê:**
  1. O rastreamento de localização envolve permissões em tempo de execução (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`), comportamento em segundo plano, consumo de bateria e integração com provedores de GPS, o que adiciona risco técnico alto logo no início.
  2. Manter a Sprint 1 focada exclusivamente na criação de personagem e regras de negócio garante um entregável fechado, testável e sem dependências externas de hardware/sensores.
  3. O spike na Sprint 2 permitirá avaliar precisão, frequência de atualização e impacto em bateria antes de acoplar localização à experiência do personagem.

---

## 4. Checkpoint da Fase 1

- [x] Sete decisões registradas em `docs/decisoes.md` (pendências marcadas como `"revisar na review"`).
- [x] Textos das 4 raças registrados (`Anão`, `Elfo`, `Humano`, `Orc`) — confirmar aprovação formal com o responsável de produto (**revisar na review**).
- [x] Spike de rastreamento de localização reservado para a Sprint 2 com justificativa registrada.
- [x] Objetivo da sprint em uma frase registrado no topo de `docs/decisoes.md`.
- [x] `.gitignore` de Android criado na raiz do repositório.
- [ ] Repositório Git inicializado e primeiro commit sem código de app realizado *(bloqueado: `git` não está instalado/no PATH neste ambiente).*
