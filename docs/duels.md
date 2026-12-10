# Lobby do Duels

`wild-duels.jar` é um plugin Spigot 1.8.8 dependente do Core. O lobby oferece NPCs, menus e edição de inventário; as partidas 1v1 de Gladiator, Simulator, Digger e Fast Trap executam no módulo `wild-duels-room`.

## Separação dos servidores

O lobby usa `wild-core` e `wild-duels`. As partidas usam backends separados com
`wild-core` e `wild-duels-room`, configurados no proxy. Nomes de pastas e portas
são definidos pela instalação. Veja [implantação](network.md).

O destino `duels` representa o grupo de lobbies. O proxy escolhe um destino
disponível; o relógio permite selecionar um lobby específico.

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

Os NPCs usam as entidades e a detecção de cliques compartilhadas pelo Core. Os cliques esquerdo e direito abrem os menus de modalidade, sem registrar atividade na scoreboard. A validação isolada em Spigot 1.8.8 conferiu as propriedades das nove skins, cliques esquerdo/direito/interact-at, listagem, remoção, IDs e alias. As nove assinaturas também foram verificadas com a chave pública de sessão incluída no servidor.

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

Campos ainda sem dados mostram zero. As contagens dos NPCs e menus vêm dos backends de partidas, separadas por modalidade e tamanho de equipe. As partidas dos modos implementados atualizam essas chaves pelo serviço de dados compartilhados. A scoreboard consulta o cache do Core a cada segundo, mantendo a mesma estrutura de times e alterando somente os textos modificados.

`shared-ui/scoreboard/SharedScoreboard` é a base usada por HG e Duels; cada plugin mantém sua formatação. `shared-ui/spawn/LobbySpawn` centraliza o spawn e o comando de configuração desses lobbys. Os demais sistemas usam os componentes compartilhados existentes.

## Instalação e validação

Instale `wild-core.jar` e `wild-duels.jar` em cada backend. O proxy precisa da versão que reconhece `duels` a `duels-5` e deve ser reiniciado para carregar o JAR e os destinos novos. Os destinos e diretórios são configurados no [manifesto privado de instalação](network.md).

A validação automatizada da versão está no [relatório](validation.md). A validação isolada em Spigot 1.8.8 conferiu as 14 linhas, cores, recuos, estatísticas, ausência de recriação ociosa dos times, proteções, voo, menus, cinco opções do relógio, envio do destino `duels-5`, visibilidade de membros, contagem de jogadores e spawn persistido após reconectar. O roteamento do grupo foi coberto por testes de destino disponível, recusa de reentrada e exclusão de destinos desligados ou restritos.

## Modalidades recentes na scoreboard

Os dois blocos mostram as duas últimas modalidades jogadas pelo próprio jogador. Sem histórico, permanecem Gladiator e Digger. As modalidades disponíveis são Sopa, Sumô, Gladiator, Boxing, Simulator, Digger, Fast Trap, UHC e Scrim. A leitura da scoreboard não cria nem altera o histórico; não existe troca por temporizador, ao conectar ou ao abrir menus.

O histórico fica no namespace `profile`, em `duels.recent-modes`, com até dois IDs distintos, do mais recente para o anterior. Seus IDs são `sopa`, `sumo`, `gladiator`, `boxing`, `simulator`, `digger`, `fast-trap`, `uhc` e `scrim`. Cada bloco usa `stats.duels.<id>.wins`, `.winstreak` e `.elo`, preservando o formato de dados já usado por Gladiator e Digger.

Quando as partidas forem implementadas, o fluxo que confirma o início da modalidade deverá chamar `WildDuels.activity().started(playerUuid, DuelsMode.<modalidade>)`. A chamada persiste a atividade pelo serviço de dados do Core; clicar em um seletor ou entrar em uma fila não deve executá-la. Neste estágio não há produtor de partidas, portanto o padrão permanece visível para os jogadores sem histórico.

Os testes cobrem as nove modalidades, estatísticas isoladas por modo, repetição sem duplicatas, ordem das duas últimas atividades e leitura sem gravação acidental. Registros inválidos são ignorados, e a escrita usa os IDs canônicos.
A validação em Spigot 1.8.8 confirmou o padrão sem histórico, as nove chamadas de início de modalidade, a ordem das duas últimas jogadas, a ausência de duplicatas e piscadas em uma repetição, a independência entre jogadores e a persistência após reconectar. Esses inícios foram simulados apenas pelo auxiliar isolado de teste; nenhum comando ou menu de produção registra partidas neste estágio.


## Menus de Sopa e Sumo

Os NPCs de Sopa e Sumo abrem menus de 27 slots observados no servidor de referência. Sopa oferece Solo (sopa no slot 10) e Duplas (duas sopas no slot 11); Sumo oferece apenas Solo (laço no slot 10). Ambos exibem Selecionar mapa, em papel no slot 16, com a indicação de Rank Native. Os slots desta seção são índices internos, começando em zero.

O seletor mantém a mensagem observada `O seletor de mapas ainda não está disponível.`. Na referência, as opções Solo/Duplas entram diretamente na sala, sem outro submenu. Nesta implementação, as opções informam que as partidas ainda não estão disponíveis, preservam o inventário aberto e não alteram o histórico de atividade. Não há fila ou partida simulada. Os demais menus seguem a configuração descrita abaixo.

Os testes isolados em Spigot 1.8.8 validaram abertura por clique esquerdo, direito e interact-at, títulos, slots, materiais, quantidades, lores, respostas dos botões e proteção do inventário nos dois menus.


## Opções das nove modalidades

Todos os menus têm 27 slots e Selecionar mapa no índice 16. As opções de jogar começam no índice 10; a quantidade do item é 1 para Solo, 2 para Duplas e 4 para Quartetos. Modalidades com editor têm uma bigorna no índice 15.

| Modalidade | Ícone | Equipes | Editor |
| --- | --- | --- | --- |
| Sopa | Sopa | Solo, Duplas | Não |
| Sumo | Laço | Solo | Não |
| Gladiator | Grades de ferro | Solo, Duplas | Sim |
| Simulator | Teia | Solo, Duplas | Sim |
| Digger | Ovo do dragão | Solo | Sim |
| Fast Trap | Parede de pedregulho | Solo | Sim |
| UHC | Maçã dourada | Solo, Duplas, Quartetos | Sim |
| Scrim | Bigorna | Solo | Sim |
| Boxing | Espada de diamante | Solo | Não |

O editor usa o formato do Academy: 54 slots, faixa separadora de vidro, dois cliques para trocar posições, redefinir (48), voltar (49) e salvar (50). Os formatos são persistidos pelo Core em `duels-kit-layouts`, usando o ID da modalidade como chave. Salvar e voltar retornam ao menu de origem. Itens do editor não podem ser retirados para o inventário pessoal. Sair sem salvar descarta as alterações; redefinir só é persistido ao salvar.

`shared-ui/kit/KitDefaults` concentra os kits já existentes do Academy, preservando seus layouts. Gladiator, Simulator, Digger e Scrim reutilizam esses modelos. Fast Trap usa inicialmente o modelo de Arena Build, e UHC usa uma composição inicial de combate; esses dois kits não foram conferidos no servidor de referência. A implementação das partidas permanece pendente; selecionar Solo/Duplas/Quartetos informa essa indisponibilidade.


## Partidas disponíveis

O Solo de Gladiator, Simulator, Digger e Fast Trap envia ao backend configurado.
Esses modos incluem arenas pré-prontas, combate, estatísticas e leaderboards
de Rating/Winstreak na espera. Duplas, Quartetos e as demais modalidades continuam
indisponíveis. O seletor visual de mapas do lobby ainda não escolhe uma arena.
Consulte [salas Duels](duels-rooms.md) e os detalhes de [Gladiator](gladiator.md),
[Simulator](simulator.md) e [Digger/Fast Trap](digger-fast-trap.md).
