<div align="center">

<img src="docs/assets/logo.png" alt="Logo WildMC" width="260" />

# WildMC

**Network de minigames para Minecraft 1.8.8 — monorepo BungeeCord + Spigot.**

Serviços centralizados no Core, persistência em MySQL e módulos dedicados à autenticação, aos lobbys, ao Academy, ao Hunger Games e ao Duels.

![Java](https://img.shields.io/badge/Java-8%20%7C%2021-orange)
![Minecraft](https://img.shields.io/badge/Minecraft-1.8.8-62B47A)
![Build](https://img.shields.io/badge/Build-Gradle-02303A)
![Status](https://img.shields.io/badge/Status-em%20desenvolvimento-yellow)

</div>

---

WildMC é um projeto de recriação de sistemas e interfaces de uma network de Minecraft. A proposta é reunir serviços compartilhados em um Core e manter as regras de cada servidor em plugins próprios.

Esta é uma versão inicial em desenvolvimento. A presença de um menu, NPC ou produto na interface não significa que toda a modalidade ou benefício descrito já esteja implementado.

## Conteúdo

- [Arquitetura](#arquitetura)
- [Estrutura do repositório](#estrutura-do-repositório)
- [Organização dos sistemas](docs/architecture.md)
- [Sistemas disponíveis](#sistemas-disponíveis)
- [Clans da network](docs/clans.md)
- [Ranks e XP por modalidade](docs/ranks.md)
- [Requisitos e compilação](#requisitos-e-compilação)
- [Instalação da network](#instalação-da-network)
- [Pastas e atualização dos servidores](docs/network.md)
- [Configurações e credenciais](#configurações-e-credenciais)
- [Comandos principais](#comandos-principais)
- [Dados compartilhados](#dados-compartilhados)
- [Validação](#validação)
- [Estado do desenvolvimento](#estado-do-desenvolvimento)
- [Desenvolvimento e publicação](#desenvolvimento-e-publicação)

## Arquitetura

```mermaid
flowchart TD
    Client[Jogador] --> Proxy[BungeeCord + wild-proxy-core]
    Proxy --> Login[Login + wild-login + wild-core]
    Proxy --> Lobby[Lobbys + wild-lobby + wild-core]
    Proxy --> Academy[Academy Lobby + wild-academy + wild-core]
    Proxy --> HG[HG Lobby 1 a 5 + wild-hg + wild-core]
    Proxy --> Duels[Duels Lobby 1 a 5 + wild-duels + wild-core]
    Login --> Database[(MySQL wildmc)]
    Lobby --> Database
    Academy --> Database
    HG --> Database
    Duels --> Database
    Shared[Código shared-ui] -. compilado em .-> Lobby
    Shared -. compilado em .-> Academy
    Shared -. compilado em .-> HG
    Shared -. compilado em .-> Duels
    Platform[shared-platform] -. incluído no Core .-> Login
    Platform -. incluído no Core .-> Lobby
    Platform -. incluído no Core .-> Academy
    Platform -. incluído no Core .-> HG
    Platform -. incluído no Core .-> Duels
```

| Componente | Responsabilidade |
| --- | --- |
| **wild-core** | Conexão MySQL, dados compartilhados, clans, tags, comunicação, anúncios, TAB, bossbar e serviços da loja. |
| **wild-proxy-core** | MOTD, roteamento entre servidores, identificação/autenticação premium e party da network. |
| **wild-login** | Registro e login de contas offline, spawn e restrições durante a autenticação. |
| **wild-lobby** | Spawn, hotbar, menus, NPCs, scoreboard, visibilidade e proteções do Lobby. |
| **wild-duels** | Cinco lobbys de Duels, nove NPCs com menus, editores de inventário, scoreboard por atividade e sistemas compartilhados de lobby. |
| **wild-duels-room** | Partidas 1v1 de Gladiator, Simulator, Digger e Fast Trap, mapas, salas pré-prontas e rankings da espera. |
| **wild-hg-room** | Backend de sala HG, espera compartilhada, proteções e disponibilidade no MySQL. |
| **wild-hg** | Cinco lobbys de HG, scoreboard, NPCs de modalidades, rankings de HG/Scrim e pódio Top XP com skins. |
| **wild-academy** | Lobby do Academy, menus de treino, editor de kits, estatísticas, XP, ranks e hologramas de leaderboard. |
| **shared-platform** | Entidades visuais, detecção de cliques, NPCs e apresentação de leaderboards, incluídos no JAR do Core. |
| **shared-ui** | Perfil, skins, navegação, hotbar, visibilidade, proteções e fly, compilados nos plugins que os utilizam. |

O Core é obrigatório nos servidores Spigot. Se o banco não puder ser inicializado, o servidor não continua operando com dados incompletos.

O plugin do proxy é instalado apenas no BungeeCord. Os módulos `shared-ui` e `shared-platform` não exigem um plugin separado.

## Estrutura do repositório

```text
.
├── wild-core/
├── wild-proxy-core/
├── wild-login/
├── wild-hg-room/
├── wild-hg/
├── wild-duels-room/
├── wild-duels/
├── wild-lobby/
├── wild-academy/
│   └── src/
│       ├── main/
│       │   ├── java/          Código do módulo
│       │   ├── config/        Modelos de configuração por sistema
│       │   └── resources/     Metadados e recursos do plugin
│       └── test/             Testes, quando presentes
├── shared-platform/         Base de entidades incluída no Core
├── shared-ui/
│   └── src/main/java/        Interfaces e comandos compartilhados
├── docs/
│   ├── architecture.md
│   ├── hg.md
│   ├── duels.md
│   ├── academy.md
│   ├── network.md
│   ├── validation.md
│   ├── menus.md
│   ├── entities.md
│   ├── persistence.md
│   ├── skins.md
│   ├── party.md
│   └── shop.md
├── config/network-servers.example.json  Exemplo público de implantação
├── scripts/deploy-plugins.ps1   Instalação dos JARs na Network
├── libs/                     Dependências locais; binários ignorados pelo Git
├── gradle/wrapper/
├── build.gradle
├── settings.gradle
├── gradlew
├── gradlew.bat
└── .gitignore
```

As classes estão agrupadas por sistema dentro de `src/main/java/br/com/wildmc/`: `damage`, `menu`, `npc`, `leaderboard`, `shop`, `auth`, `network` e outros pacotes conforme o módulo. Os testes seguem os mesmos pacotes em `src/test/java`. Consulte o [mapa completo dos sistemas](docs/architecture.md).

A estrutura `src` exemplificada no Academy também é usada nos demais módulos, conforme suas necessidades. A pasta `build` é gerada pelo Gradle e não faz parte dos arquivos versionados.

## Sistemas disponíveis

### Core e comunicação

- Dados de jogador compartilhados via MySQL, pool de conexões e gravação assíncrona.
- Confirmação de persistência antes de transferir jogadores entre servidores.
- Tags selecionáveis no chat com `/tag`.
- Prioridade visual: **Staff → Criadores → Eventos → VIPs → Membro**.
- TAB, bossbar, anúncios automáticos e tratamento de comandos.
- Biblioteca inicial de skins para novas contas offline.
- Seleção e restauração de skins centralizadas no Core, com a skin inicial separada da personalizada.
- Serviços de pedidos, pagamentos Pix e entrega de ranks.

### Proxy e autenticação

- MOTD configurável e encaminhamento para lobbys disponíveis.
- Contas premium autenticadas pelo proxy; contas offline passam pelo Login.
- Senhas de contas offline armazenadas com PBKDF2, salt individual e hash.
- Parties com convites, liderança, chat e transferência entre servidores.

A party mantém estado de sessão no proxy. Reiniciar o proxy encerra parties e convites. Consulte [docs/party.md](docs/party.md).

O Core e o proxy precisam estar na mesma versão para a confirmação de gravação durante as transferências. Consulte [docs/persistence.md](docs/persistence.md) para detalhes da fila, atualização e limites.

As tags atualizam os times quando a aparência muda ou uma scoreboard é substituída. Os registros de jogadores que saem são removidos. A separação das skins e a migração do formato anterior estão documentadas em [docs/skins.md](docs/skins.md).

### Lobby

- Spawn configurável, hotbar protegida e seletor de lobbys.
- NPCs com identificação e textura de jogador.
- Perfil, preferências, estatísticas e biblioteca de skins.
- Visibilidade de jogadores e fly conforme o acesso.
- Loja com menus de planos, benefícios, cupons e pedidos.
- NPC Walls com seleção de Solo, Duplas, Trios e Quartetos, contadores e destinos configuráveis.

### HG

- Cinco lobbys independentes com spawn, hotbar, perfil, fly e proteções.
- NPCs de HG, Scrim e Eventos, com texturas assinadas e horários do Scrim.
- Scoreboard de wins, kills, moedas e jogadores.
- Rankings Top 100 de Clans, XP, Kills e Wins, divididos em dez páginas.
- Seletor separado entre HG Mix e Scrim, com atualização dos quatro rankings.
- Pódio dos três maiores valores de XP do HG, com nome, EXP e skin do jogador.
- Textura padrão para lugares vazios e cache persistente de skins.

O NPC HG abre o seletor de salas, com quantidade de jogadores e partida rápida. A primeira sala usa um backend separado com a espera compartilhada. Veja [Salas de HG](docs/hg-rooms.md).

HG tem salas com início manual, combate e restauração de mapas. Scrim ainda não está implementado. O Core oferece clans; o ranking de clans ainda não calcula pontuação competitiva. Veja [o guia do HG](docs/hg.md) para comandos, dados e limites.

### Duels

Nove NPCs de modalidades com skins assinadas, IDs persistentes e comandos de posicionamento e remoção. Cinco lobbys com scoreboard das duas últimas modalidades jogadas (Gladiator e Digger como padrão), voo, hotbar, perfil, bússola, visibilidade e seletor de lobbies. Dano, fome, mobs e clima são protegidos. Os dados são compartilhados pelo Core. Os nove NPCs abrem menus de modalidade, com opções Solo, Duplas e Quartetos conforme o modo. Seis modalidades oferecem editor de inventário com formatos salvos pelo Core. Gladiator, Simulator, Digger e Fast Trap têm partidas 1v1 em `wild-duels-room`: salas pré-prontas, cadastro de mapas, sopa, ELO, winstreak, resultados e leaderboards da espera. O seletor visual de mapas e partidas de Duplas/Quartetos continuam pendentes. Veja [Duels](docs/duels.md) e [salas Duels](docs/duels-rooms.md).

### Academy

- NPCs e menus para modalidades e treinos.
- Editor de posição dos itens dos kits.
- Treino de Damage com entrada por região, frequência, nível, recraft, armadura, drops e Wither definidos pelo NPC.
- Cura por sopa, recordes pessoais e restauração do inventário ao sair do treino.
- Estatísticas, comandos de rank e progressão de XP configurável.
- Leaderboard TOP 100 dividida em dez páginas.
- Holograma seletor independente para Ranking, Kills e Max. Streak.
- Bloqueio de dano e clima fixo no mundo do lobby.

O Damage funciona dentro do Academy-lobby: a entrada na região entrega o kit e inicia o treino com as opções escolhidas no NPC. A morte conta nas estatísticas, desconta 2 XP e devolve o jogador à saída com seu inventário anterior.

A seleção aceita blocos individuais, contorno por pontos ou retângulo. Cada seleção cobre a coluna vertical completa, sem comando de altura. Os passos de configuração estão em [Academy e Damage](docs/academy.md).

### Loja e pagamentos

O Core inclui integração com Mercado Pago, QR Code exibido em mapa e registro de entrega no MySQL. As cobranças vêm **desativadas** nos modelos públicos.

Preços e textos são exemplos configuráveis. Benefícios ainda sem implementação não passam a funcionar apenas por constarem na descrição de um produto. Consulte [docs/shop.md](docs/shop.md) para configuração e limitações.

## Requisitos e compilação

| Item | Uso |
| --- | --- |
| JDK 21 | Executar o Gradle e compilar a API do proxy usada pelo projeto. |
| JDK 8 | Toolchain dos plugins Spigot 1.8.8. |
| Spigot 1.8.8 | Ambiente dos servidores de Login, Lobby, Academy e HG. |
| BungeeCord compatível | Proxy e bibliotecas correspondentes à distribuição escolhida. |
| MySQL/MariaDB | Persistência compartilhada. |

Algumas partes usam NMS/CraftBukkit `v1_8_R3`, portanto não são plugins genéricos para qualquer versão do Minecraft.

As bibliotecas locais não são enviadas ao GitHub. Antes de compilar, siga [libs/README.md](libs/README.md).

**Windows**

```powershell
.\gradlew.bat build releaseJars
```

**Linux**

```bash
bash gradlew build releaseJars
```

Os plugins prontos ficam em:

```text
build/release/plugins/
├── wild-core.jar
├── wild-proxy-core.jar
├── wild-login.jar
├── wild-lobby.jar
├── wild-hg-room.jar
├── wild-hg.jar
├── wild-duels-room.jar
├── wild-duels.jar
└── wild-academy.jar
```

Os nomes dos JARs não incluem a versão. O arquivo auxiliar `wild-core-plain.jar`, quando gerado dentro do módulo, não deve ser instalado.

Para executar somente os testes:

```powershell
.\gradlew.bat test
```

## Instalação da network

| Papel | Plugins |
| --- | --- |
| Proxy | `wild-proxy-core.jar` |
| Login | `wild-core.jar` + `wild-login.jar` |
| Lobby principal | `wild-core.jar` + `wild-lobby.jar` |
| Academy | `wild-core.jar` + `wild-academy.jar` |
| Lobby HG | `wild-core.jar` + `wild-hg.jar` |
| Sala HG | `wild-core.jar` + `wild-hg-room.jar` |
| Lobby Duels | `wild-core.jar` + `wild-duels.jar` |
| Sala Duels | `wild-core.jar` + `wild-duels-room.jar` |

1. Prepare o banco `wildmc` e um usuário próprio para a aplicação.
2. Configure o mesmo banco nos servidores Spigot.
3. Configure no BungeeCord os destinos da network, incluindo `login`, `lobby`, `academy-lobby` e os grupos `hg` a `hg-5` e `duels` a `duels-5`.
4. Habilite o encaminhamento de informações do proxy e o suporte a BungeeCord nos backends.
5. Mantenha os backends acessíveis apenas pelo proxy; defina os endereços de escuta conforme a implantação.
6. Instale os JARs correspondentes e inicie os serviços.
7. Configure os spawns e posicione NPCs, leaderboard e seletor com os comandos administrativos.

Na autenticação mista, a validação premium é feita pelo proxy; não substitua essa validação por uma simples consulta de nome.

Para atualizar, desligue o servidor, substitua os JARs e mantenha as pastas de dados. Ao migrar de builds antigos, remova as cópias com sufixo `0.1.0-SNAPSHOT`, inclusive em `plugins/update`. Deve existir somente um JAR instalado de cada plugin. Não use `/reload`.

Diretórios, portas e destinos são definidos por cada instalação e não são publicados. Use o [guia de implantação](docs/network.md) e mantenha o manifesto real em `config/network-servers.local.json`, ignorado pelo Git.

## Configurações e credenciais

As configurações públicas são divididas por sistema:

```text
wild-core/src/main/config/
├── config/
│   ├── database.yml
│   ├── broadcast.yml
│   └── features.yml
├── shop/
│   ├── enabled.yml
│   ├── mercado-pago.yml
│   ├── products.yml
│   └── ...
└── initial-skins/
    └── ...
```

O Gradle reúne os fragmentos de cada grupo no YAML correspondente durante a compilação. No servidor, os plugins carregam os arquivos gerados em `plugins/<plugin>/`.

Os fragmentos das sources são modelos de distribuição, não cópias das configurações da sua máquina.

| Variável de ambiente | Finalidade |
| --- | --- |
| `WILD_DB_USERNAME` | Sobrescreve o usuário do banco. |
| `WILD_DB_PASSWORD` | Sobrescreve a senha do banco. |
| `WILD_MERCADO_PAGO_TOKEN` | Token privado da integração de pagamentos. |

Exporte essas variáveis no ambiente do processo Java. Os plugins não carregam arquivos `.env` automaticamente.

Não versione tokens, senhas, arquivos de jogadores, logs, mundos ou cópias de bancos. O `.gitignore` exclui os diretórios de execução e os binários locais.

## Comandos principais

### Jogadores

| Comando | Função |
| --- | --- |
| `/register <senha> <senha>` | Registrar uma conta offline no Login. |
| `/login <senha>` | Autenticar uma conta offline. |
| `/tag` | Listar as tags disponíveis no chat e selecionar uma delas. |
| `/perfil` | Abrir o perfil. |
| `/prefs` | Abrir as preferências. |
| `/skin` | Abrir a biblioteca de skins. |
| `/statistics`, `/stats` | Abrir as estatísticas. |
| `/fly` | Alternar o voo, conforme o acesso. |
| `/loja`, `/shop` | Abrir a loja no Lobby. |
| `/rank`, `/ranking` | Consultar o rank, XP e posição no Academy. |
| `/ranklist` | Exibir a lista de ranks do Academy. |
| `/wdamage sair` | Encerrar o treino de Damage e voltar à saída. |
| `/party`, `/pc` | Gerenciar a party e conversar com seus membros. |

### Administração

| Comando | Função |
| --- | --- |
| `/wsetlogin` | Definir o spawn do Login. |
| `/wsetlobby` | Definir o spawn do Lobby, Academy, HG ou Duels, conforme o servidor. |
| `/wbuild` | Alternar o modo de construção nos lobbys que oferecem o comando. |
| `/wnpc set <modalidade>` | Criar um NPC do Lobby. |
| `/wanpc set <modalidade>` | Criar um NPC do Academy. |
| `/wdnpc set <modalidade>` | Criar um NPC do Duels; `list` lista IDs e `remove <id>` remove. |
| `/whnpc set <scrim\|hg\|eventos>` | Criar um NPC do HG. |
| `/whnpc set <top1\|top2\|top3>` | Posicionar os lugares do pódio Top XP do HG. |
| `/whnpc list`, `/whnpc remove <id>` | Listar ou remover NPCs do HG. |
| `/whlb set <clans\|xp\|kills\|wins\|selector>` | Criar um ranking ou seletor de modo do HG. |
| `/whlb list`, `/whlb remove <id>` | Listar ou remover hologramas do HG. |
| `/wdamage selecionar`, `/wdamage ponto`, `/wdamage desfazer`, `/wdamage limpar`, `/wdamage visualizar` | Marcar e conferir o contorno da arena. Requer `wild.academy.damage.admin`. |
| `/wdamage pos1`, `/wdamage pos2`, `/wdamage saida`, `/wdamage salvar` | Definir retângulo, saída e salvar a arena de Damage. |
| `/wdamage info`, `/wdamage remover` | Consultar ou remover a arena de Damage. |
| `/wnpc remove <id>`, `/wanpc remove <id>` | Remover NPCs por ID. |
| `/walb set` | Criar a leaderboard. |
| `/walb set selector` | Posicionar o seletor separado da leaderboard. |
| `/walb list` | Consultar os IDs. |
| `/walb selector remove <id>` | Remover apenas o seletor. |
| `/walb remove <id>` | Remover a leaderboard. |

Os comandos administrativos exigem as permissões declaradas pelos plugins. Os comandos e aliases podem variar conforme o módulo instalado.

## Dados compartilhados

- O UUID identifica os dados compartilhados do jogador.
- Preferências, seleção de tag, skin e layouts são persistidos no MySQL.
- Os plugins carregam os dados compartilhados durante a conexão do jogador.
- Estatísticas e XP do Academy possuem suas próprias tabelas.
- O HG utiliza `profile/stats.hg` para wins, kills, moedas e XP; os rankings e o pódio leem essas mesmas estatísticas.
- Pedidos e ranks adquiridos usam persistência e controle de entrega.
- Posições de NPCs, spawns e hologramas pertencem à configuração local de cada servidor.

Compartilhar o banco não substitui o encaminhamento correto de UUIDs pelo proxy. Permissões externas também não se tornam globais automaticamente apenas porque as tags são compartilhadas.

## Validação

A suíte automatizada é executada por `gradlew build`; os resultados da versão estão no [relatório de validação](docs/validation.md). A base também passou por validação de integração com proxy, Login, dois lobbys e Academy usando o mesmo banco isolado, além dos testes específicos do HG. Foram conferidos autenticação, transferências, dados, skins, party, entrega simulada de tags e reinicialização da network. No HG, os testes de integração também cobrem paginação, troca de modo, pódio de XP e atualização de skins; no Lobby, cobrem o menu Walls. O instalador foi validado em uma estrutura isolada de servidores. Consulte [o relatório de validação](docs/validation.md) para os resultados e limites do teste.

## Estado do desenvolvimento

Esta versão disponibiliza a base da network e as interfaces já reproduzidas. Ainda há trabalho nas partidas e na operação em produção:

- HG oferece início manual; Scrim, Walls e Duels de modalidades diferentes das quatro documentadas ainda não têm partidas implementadas.
- Duplas/Quartetos, seleção de mapas pelo menu e habilidades especiais de kits ainda precisam de implementação.
- O Damage funciona no Academy-lobby após configurar a região e a saída; as demais modalidades ainda dependem de seus sistemas de partidas.
- A ordenação de kits e os menus não representam um sistema completo de compra/desbloqueio de habilidades.
- A progressão de XP usa limites configuráveis; alguns limites foram adaptados. O ganho por kill é configurável e deve ser revisado antes do uso.
- As leaderboards consultam os dados disponíveis; o visual completo do rank não foi integrado a todas as linhas dos hologramas.
- Integrações financeiras exigem homologação da própria instalação. Revogação automática após reembolsos e contestações não está implementada.

Os testes cobrem os componentes implementados; partidas ainda não implementadas e pagamentos reais exigem validação própria.

## Desenvolvimento e publicação

O projeto não tem vínculo oficial declarado com o servidor usado como referência. Este repositório não concede direitos sobre marcas, mapas, skins ou outros materiais de terceiros. Nenhuma licença de uso ou redistribuição do código foi definida nesta publicação.

A base de NPCs, hologramas e leaderboards está descrita em [Entidades compartilhadas](docs/entities.md).

A organização dos menus e a leitura de destinos estão descritas em [Menus e configurações](docs/menus.md).

A distribuição dos pacotes, os limites entre módulos e os caminhos de configuração estão em [Organização do código](docs/architecture.md).

O status de OP também é compartilhado pelo banco: `/op` e `/deop` propagam entre os backends. A migração dos operadores locais e os detalhes de UUIDs estão em [Operadores da network](docs/operators.md).
