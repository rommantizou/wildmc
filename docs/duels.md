# Lobby do Duels

`wild-duels.jar` é um plugin Spigot 1.8.8 dependente do Core. Esta etapa contém o lobby; partidas, filas, matchmaking e cálculo de Elo ainda não estão implementados.

## Servidores

| Pasta relativa a Network | Destino no proxy | Porta |
| --- | --- | --- |
| Duels/Duels-1 | duels | 25580 |
| Duels/Duels-2 | duels-2 | 25581 |
| Duels/Duels-3 | duels-3 | 25582 |
| Duels/Duels-4 | duels-4 | 25583 |
| Duels/Duels-5 | duels-5 | 25584 |

Cada pasta mantém seu próprio `iniciar.bat`, ID e configuração. O mapa do lobby fica na pasta `world` de cada servidor. A instalação local recebeu o mapa fornecido para os cinco Duels; os mundos não são distribuídos nas sources. Não foram copiados mundos, posições de NPCs ou dados de jogadores do HG.

O destino `duels`, usado pelo NPC e pela bússola, representa o grupo. O proxy escolhe um dos cinco destinos disponíveis e permitidos. O relógio seleciona um destino específico; um destino desligado mostra `Esse lobby está desligado.`. Entrar na network continua usando o fluxo de Login e dos lobbys principais.

## Sistemas e comandos

- Hotbar protegida: bússola no slot 1, perfil no 2, visibilidade no 8 e relógio no 9.
- Perfil, preferências, estatísticas, biblioteca de skins e retorno ao lobby principal pela bússola.
- Visibilidade compartilhada: membros e VIPs podem ser ocultados; staff e criadores com acesso continuam visíveis.
- Voo conforme o acesso de VIP/staff ou permissão específica.
- Dano, fome, mobs, chuva, explosões e fogo bloqueados; horário mantido de dia.
- Bloqueio de construção e proteção de itens, inventário e interações.
- Entrada, respawn e retorno do void usam o spawn configurado.

| Comando | Uso | Permissão |
| --- | --- | --- |
| `/wsetlobby` | Define o spawn do Duels atual | `wild.duels.setspawn` |
| `/wbuild` | Alterna a construção administrativa | `wild.duels.build` |
| `/fly` | Alterna o voo | `wild.duels.fly` ou acesso VIP/staff pelo Core |
| `/wdnpc set <modalidade>` | Posiciona um NPC e atribui um ID | `wild.duels.npc` |
| `/wdnpc list` | Lista os IDs dos NPCs | `wild.duels.npc` |
| `/wdnpc remove <id>` | Remove um NPC salvo | `wild.duels.npc` |

### NPCs das modalidades

O comando `/wnpc` é um alias de `/wdnpc` neste servidor. As modalidades são `sopa`, `sumo`, `gladiator`, `boxing`, `simulator`, `digger`, `fast-trap`, `uhc` e `scrim`. Também são aceitos `sumô` e `fast trap`. O NPC usa a posição e direção do administrador, com nome verde-escuro em negrito e `&e0 jogando` abaixo. As posições e IDs ficam no arquivo de configuração de cada lobby.

As nove texturas assinadas ficam em `wild-duels/src/main/config/config/npc-textures.yml`; Digger reutiliza a textura do Academy. Sumô tem modelo slim. As texturas fornecidas de Boxing, Digger, Fast Trap e Scrim têm modelo clássico; precisam de novos pares assinados com metadado slim para mudar os braços. O plugin preserva os valores assinados.

Os NPCs usam as entidades e a detecção de cliques compartilhadas pelo Core. Os cliques esquerdo e direito respondem `Em breve.` até a implementação dos menus e partidas, sem registrar atividade na scoreboard. A validação isolada em Spigot 1.8.8 conferiu as propriedades das nove skins, cliques esquerdo/direito/interact-at, listagem, remoção, IDs e alias. As nove assinaturas também foram verificadas com a chave pública de sessão incluída no servidor.

## Scoreboard e dados

A scoreboard tem o título `&2&lDUELS`, dois blocos de modalidades em amarelo e Wins, Winstreak e Elo em branco, com valores verdes. Os seis campos mantêm o recuo inicial. A linha de jogadores é cinza com valor azul-claro, e o endereço final é amarelo.

Os dados vêm do namespace `profile` do Core:

| Chave | Campo |
| --- | --- |
| `stats.duels.gladiator.wins` | Wins do Gladiator |
| `stats.duels.gladiator.winstreak` | Winstreak do Gladiator |
| `stats.duels.gladiator.elo` | Elo do Gladiator |
| `stats.duels.digger.wins` | Wins do Digger |
| `stats.duels.digger.winstreak` | Winstreak do Digger |
| `stats.duels.digger.elo` | Elo do Digger |

Campos ainda sem dados mostram zero. A contagem de jogadores corresponde ao servidor atual. As partidas futuras deverão atualizar essas chaves pelo serviço de dados compartilhados. A scoreboard consulta o cache do Core a cada segundo, mantendo a mesma estrutura de times e alterando somente os textos modificados.

`shared-ui/scoreboard/SharedScoreboard` é a base usada por HG e Duels; cada plugin mantém sua formatação. `shared-ui/spawn/LobbySpawn` centraliza o spawn e o comando de configuração desses lobbys. Os demais sistemas usam os componentes compartilhados existentes.

## Instalação e validação

Instale `wild-core.jar` e `wild-duels.jar` em cada backend. O proxy precisa da versão que reconhece `duels` a `duels-5` e deve ser reiniciado para carregar o JAR e os destinos novos. O [mapa de instalação](network.md) inclui os cinco Duels.

A compilação dos sete plugins passou, com 111 testes automatizados. A validação isolada em Spigot 1.8.8 conferiu as 14 linhas, cores, recuos, estatísticas, ausência de recriação ociosa dos times, proteções, voo, menus, cinco opções do relógio, envio do destino `duels-5`, visibilidade de membros, contagem de jogadores e spawn persistido após reconectar. O roteamento do grupo foi coberto por testes de destino disponível, recusa de reentrada e exclusão de destinos desligados ou restritos.

## Modalidades recentes na scoreboard

Os dois blocos mostram as duas últimas modalidades jogadas pelo próprio jogador. Sem histórico, permanecem Gladiator e Digger. As modalidades disponíveis são Sopa, Sumô, Gladiator, Boxing, Simulator, Digger, Fast Trap, UHC e Scrim. A leitura da scoreboard não cria nem altera o histórico; não existe troca por temporizador, ao conectar ou ao abrir menus.

O histórico fica no namespace `profile`, em `duels.recent-modes`, com até dois IDs distintos, do mais recente para o anterior. Seus IDs são `sopa`, `sumo`, `gladiator`, `boxing`, `simulator`, `digger`, `fast-trap`, `uhc` e `scrim`. Cada bloco usa `stats.duels.<id>.wins`, `.winstreak` e `.elo`, preservando o formato de dados já usado por Gladiator e Digger.

Quando as partidas forem implementadas, o fluxo que confirma o início da modalidade deverá chamar `WildDuels.activity().started(playerUuid, DuelsMode.<modalidade>)`. A chamada persiste a atividade pelo serviço de dados do Core; clicar em um seletor ou entrar em uma fila não deve executá-la. Neste estágio não há produtor de partidas, portanto o padrão permanece visível para os jogadores sem histórico.

Os testes cobrem as nove modalidades, estatísticas isoladas por modo, repetição sem duplicatas, ordem das duas últimas atividades e leitura sem gravação acidental. Registros inválidos são ignorados, e a escrita usa os IDs canônicos.
A validação em Spigot 1.8.8 confirmou o padrão sem histórico, as nove chamadas de início de modalidade, a ordem das duas últimas jogadas, a ausência de duplicatas e piscadas em uma repetição, a independência entre jogadores e a persistência após reconectar. Esses inícios foram simulados apenas pelo auxiliar isolado de teste; nenhum comando ou menu de produção registra partidas neste estágio.
