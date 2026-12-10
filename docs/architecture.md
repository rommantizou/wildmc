# Organização do código

O repositório usa módulos Gradle por plugin e pacotes Java por sistema. As classes de entrada continuam na raiz de cada módulo (`WildCorePlugin`, `WildProxyCore`, `WildLogin`, `WildLobbyPlugin`, `WildAcademy` e `WildHg`), preservando os nomes declarados em `plugin.yml` e `bungee.yml`.

## Mapa dos sistemas

Os caminhos abaixo são relativos a `src/main/java/` de cada módulo.

| Módulo | Pacote base | Pastas de sistemas |
| --- | --- | --- |
| `wild-core` | `br/com/wildmc/core` | `database`, `service/data`, `service/tag`, `service/skin`, `service/display`, `service/broadcast`, `service/party`, `listener`, `shop` |
| `wild-proxy-core` | `br/com/wildmc/proxy` | `auth`, `network`, `party` |
| `wild-login` | `br/com/wildmc/login` | `auth` |
| `wild-lobby` | `br/com/wildmc/lobby` | `npc`, `menu`, `shop` |
| `wild-academy` | `br/com/wildmc/academy` | `damage`, `menu`, `npc`, `lobby`, `rank`, `leaderboard` |
| `wild-duels` | `br/com/wildmc/duels` | `model`, `service`, `npc`, `menu`, `scoreboard` |
| `wild-duels-room` | `br/com/wildmc/duels` | `room`, `gladiator` (motor compartilhado de partidas) |
| `wild-hg-room` | `br/com/wildmc/hg/room` | `match`, `world`, `hotbar`, `ranking`, `scoreboard` |
| `wild-hg` | `br/com/wildmc/hg` | `npc`, `scoreboard`, `menu` |
| `shared-ui` | `br/com/wildmc/shared/ui` | `profile`, `navigation`, `hotbar`, `visibility`, `protection`, `flight`, `spawn`, `scoreboard`, `kit` |
| `shared-platform` | `br/com/wildmc/platform` | `entity`, `leaderboard`, `menu`, `config`, `network` |

### Core

- `database`: conexões e acesso aos dados persistidos.
- `service/data`: cache de dados de jogador, gravação e confirmação de transferência.
- `service/tag`: tags, prioridade, equipes e sufixos de rank.
- `service/skin`: texturas e estado da skin inicial/personalizada.
- `service/display`: TAB e bossbar.
- `service/broadcast` e `service/party`: anúncios e ponte de party.
- `shop`: pedidos, Pix, aprovação e entrega.
- `service/ServiceRegistry`: registro usado pelos plugins para obter os serviços do Core.

### Academy

- `damage`: configuração, kit, menus, região, seleção e execução do treino.
- `menu`: modalidades, eventos, Arena Build, catálogos e edição de kits.
- `npc`: NPCs e abertura dos menus correspondentes.
- `lobby`: hotbar e proteções do lobby do Academy.
- `rank`: consultas e apresentação dos ranks no chat.
- `leaderboard`: consultas, comandos, paginação e seletor.

O `WildAcademy` ainda coordena o ciclo das estatísticas e da scoreboard. A reorganização dos pacotes não altera regras de treino ou de progressão.

### Lobby, HG e interfaces compartilhadas

Os NPCs pertencem ao pacote `npc` de cada plugin. O menu do Walls fica em `wild-lobby/menu`. A loja visual fica em `wild-lobby/shop`, enquanto pagamentos e entrega ficam no Core. No HG, a scoreboard tem seu próprio pacote; consultas, seleção HG/Scrim e pódio são compartilhados entre lobby e sala em `shared-ui/hg`.

`shared-ui` agrupa as interfaces reutilizadas: `profile` contém os menus, catálogo e biblioteca visual de skins; `navigation` contém a bússola e o relógio; os demais pacotes cuidam de hotbar, visibilidade, proteções e voo.

### Proxy e Login

No proxy, `auth` cuida da autorização premium/offline, `network` do roteamento e da confirmação de gravação antes das transferências, e `party` dos grupos e convites. No Login, `auth/Passwords` contém o hash e a verificação das senhas.

## Dependências

`shared-platform` é incluído no JAR do Core. `shared-ui` é compilado nos plugins Lobby, Academy, HG e Duels. Esses dois módulos não são plugins adicionais. Os plugins Spigot obtêm serviços pelo Core; o proxy utiliza mensagens da network para comunicar autenticação e transferências.

As classes auxiliares de um sistema permanecem internas ao pacote quando não são utilizadas por outro sistema. Os pontos de entrada entre pacotes são explícitos. Os testes ficam em `src/test/java`, espelhando os pacotes das classes testadas.

## Configurações, recursos e arquivos gerados

| Caminho | Conteúdo |
| --- | --- |
| `src/main/java` | Código Java organizado por sistema |
| `src/main/config/<arquivo>/` | Fragmentos públicos reunidos no YAML correspondente pelo Gradle |
| `src/main/resources` | Descritor do plugin e recursos distribuídos |
| `src/test/java` | Testes dos sistemas |
| `build/generated/config` | Configurações geradas; não editar manualmente |
| `build/release/plugins` | JARs instaláveis por papel de servidor |
| `docs` | Guias de sistemas, configuração e validação |

Os nomes das pastas de configuração representam o YAML final: `config/` gera `config.yml`, `shop/` gera `shop.yml`, `damage-arena/` gera `damage-arena.yml`. Configurações locais dos servidores, mundos e dados privados não fazem parte das sources.

## Atualização após a reorganização

Os nomes dos plugins, comandos, tabelas e chaves de configuração foram preservados. Os pacotes Java de diversos serviços mudaram; plugins externos que importam essas classes precisam atualizar seus imports e ser recompilados. Atualize os plugins da network em conjunto, mantendo as pastas de dados existentes. Não misture JARs antigos e novos nem use `/reload`.

Para validar e gerar os arquivos:

```powershell
.\gradlew.bat clean build releaseJars
```

Os menus de Duels usam `shared-ui/kit/KitEditor` para editar e persistir formatos por modalidade. Os modelos existentes do Academy ficam em `shared-ui/kit/KitDefaults`, reutilizados pelos dois plugins. O editor do Academy mantém sua navegação e dados anteriores.

`wild-hg-room` é o backend de espera de uma sala de HG. O lobby (`wild-hg/menu/HgRoomsMenu`) consulta o diretório compartilhado `shared-platform/network/HgRoomDirectory`; o backend publica sua disponibilidade pelo banco do Core. O carregamento da construção fica em `wild-hg-room/.../WaitingStructure`.

`core/service/permission/OperatorService` cuida do OP global, dos comandos e da aplicação no login. `core/database/OperatorRepository` concentra a persistência e a migração dos operadores locais.

`wild-duels-room` compartilha o motor de Gladiator, Simulator, Digger e Fast Trap. `RoomMode` define títulos e kits; `WaitingLeaderboards` cuida dos hologramas da espera. Os lobbies transferem pelo proxy e não executam combates. Veja [salas Duels](duels-rooms.md).
