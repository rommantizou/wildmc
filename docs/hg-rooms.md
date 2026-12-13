# Salas de HG

Cada sala usa um backend Spigot 1.8.8 com `wild-core` e `wild-hg-room`, separado do lobby HG. Configure o destino no proxy e reinicie os processos afetados.

## Menu do NPC

Clicar no NPC HG abre `Salas de HG`, com quatro linhas (36 slots). A sala HG #1 fica no índice interno 11, como na imagem de referência. Quando disponível, usa vidro verde, título `&aHG #1`, lore `&aAguardando por jogadores...` e `&e0 aguardando.`. O contador é atualizado com os jogadores conectados ao backend.

O slime `&bPartida rápida` fica no índice 31, centro da última linha. A descrição é `&7Clique para entrar em uma partida` e `&7disponível.`. Ele escolhe uma sala aguardando, com vagas, priorizando a mais preenchida. Se não houver sala disponível, informa no chat. Salas desligadas, preparando, fechadas ou lotadas não recebem conexões pelo seletor. O menu mantém os itens protegidos.

## Espera compartilhada

Forneça o schematic de espera em `plugins/wild-hg-room/espera-hg.schematic`. O repositório não distribui construções. Ao iniciar, o plugin cria/carrega o mundo da sala com o gerador de HG, e reconstrói o schematic em lotes no thread principal. A versão atual usa o mundo `terrain.world` (`hg-arena` por padrão), com terreno de HG e espera suspensa em Y 180. O spawn inicial é procurado em uma posição segura próxima ao centro da construção.

Esta primeira leitura suporta o formato MCEdit/Alpha, blocos vanilla de 1.8 e até um milhão de posições. Schematic com AddBlocks ou tile entities é recusado; entidades salvas não são importadas. Entidades do schematic não criam NPCs ou hologramas automaticamente.

Comandos administrativos (`wild.hg.room.admin`, padrão OP):

- `/whgroom setspawn`: define e salva posição, direção e inclinação da entrada na espera.
- `/whgroom close`: fecha novas entradas.
- `/whgroom open`: reabre uma espera preparada.
- `/whgroom maps`: mostra o mapa atual, posição na rotação e semente.
- `/whgroom nextmap`: prepara o próximo mapa; execute pelo console com a sala vazia e aguardando.

O spawn salvo é recuperado ao iniciar. A espera bloqueia dano, fome, mobs, construção, explosões, fogo, inventário e descarte. Abaixo do limite vertical de segurança, o jogador volta ao spawn.

## Comunicação e disponibilidade

`shared-platform/network/HgRoomDirectory` usa conexões do banco do Core e a tabela `wild_hg_rooms`. A sala publica ID, nome do destino, estado, quantidade e capacidade a cada segundo. O lobby consulta em segundo plano a cada dois segundos. Registros sem atualização por dez segundos deixam de aparecer como online. Falhas de banco bloqueiam entradas na sala e tornam o menu indisponível. As consultas não executam no thread principal.

IDs de sala e destinos precisam ser únicos. Cada novo backend configura `room-id`, `server-name`, `capacity`, `terrain.world`, `waiting-base-y`, `waiting-schematic` e `return-server`. A capacidade também é verificada no backend ao entrar, para cobrir mudanças entre o clique e a conexão.

## Limites desta etapa

Esta base implementa preparação da espera, entrada, saída, proteção, descoberta de salas e rotação de mapas prontos. O início manual e a vitória do último sobrevivente são controlados por `/whg`. Ainda não implementa contagem regressiva automática para iniciar nem seleção de kits. Não há cobrança nem alteração de XP por entrar na espera.

## Validação

Os testes em Spigot 1.8.8 com banco isolado conferiram o schematic carregado, entrada em backend separado, cama de retorno, menu de 36 slots, textos, vidro verde, quantidade atualizada, envio de destino nos dois botões, fechamento/reabertura e expiração de um backend desligado. Testes automatizados cobrem escolha de sala, lotação, estados indisponíveis e desempate. A transferência pelo proxy exige destinos configurados e processos reiniciados.


## Mapas prontos

A sala usa mapas completos de Minecraft 1.8.8. Cada original fica em `plugins/wild-hg-room/maps/<id>/`, com `level.dat`, `region/` e, quando existir, `data/`. Mapas são fornecidos pelo administrador; importe somente os arquivos do mundo, sem plugins ou executáveis.

Configuração:

- `maps.list: [arena]`: lista ordenada dos mapas. Para adicionar outro, copie o mundo para `maps/<id>` e inclua seu ID na lista. IDs usam letras minúsculas, números, `_` ou `-`, sem caminhos. São aceitos até 20 mapas distintos.
- `maps.current`: índice interno, começando em zero; salvo automaticamente entre partidas.
- `terrain.world`: prefixo dos mundos de execução. O nome de execução deriva do prefixo e do ID do mapa.
- `terrain.radius`: raio da borda, padrão 512, centrada em X/Z zero. Configure conforme o tamanho do mapa escolhido.
- `waiting-base-y`: altura base da espera. Ajuste conforme o schematic e o terreno do mapa.
- `match.spawn-max-y`: limite superior da busca de terreno seguro para iniciar a partida, padrão 150; evita usar construções suspensas como spawn de combate.

O original nunca recebe as alterações da partida. Na inicialização e após cada rodada, o plugin copia o mapa selecionado para um mundo separado e reconstrói a espera. `session.lock`, `uid.dat`, dados de jogadores e estatísticas locais do mundo não são importados. As estatísticas do servidor continuam no Core. Com um mapa, restaura o mesmo; com vários, avança pela lista e volta ao primeiro depois do último.

O mundo pronto carrega seu próprio seed e gerador nativo, sem o gerador personalizado `HgTerrain`. Se o mapa não tiver todos os chunks da borda salvos, o Minecraft gera a continuação conforme a semente e as configurações originais. Os parâmetros antigos `terrain.seed` e `terrain.maps.*` não controlam mais a rotação.

Os mapas devem ter terreno de jogo perto de X/Z zero, espaço para o círculo inicial com raio 24 e espaço livre na altura da espera. Colocar outro mapa na biblioteca ou alterar a lista exige reiniciar a sala para carregar a configuração. `/whgroom maps` consulta o selecionado; `whgroom nextmap`, pelo console com a sala vazia e aguardando, prepara o seguinte.

Os mundos gerados anteriormente e seus templates ficam preservados nas próprias pastas. NPCs e rankings da espera acompanham o nome do novo mundo. Administradores podem usar `/whgroom terrain` para visualizar o terreno com voo e `/whgroom waiting` para retornar.

Testes de arquivos verificam restauração repetida, preservação do original e exclusão de dados pessoais do mundo importado.


## Scoreboard da espera

Cada backend usa a base compartilhada `SharedScoreboard`, com título `&2&lDOUBLE KIT #<room-id>`, uma linha vazia, `&fIniciando em: &73:00`, `&fJogadores: <online>/<capacity>`, outra linha vazia e `&ewildmc.com.br`. A quantidade acompanha entradas e saídas, sem recriar os times a cada atualização. O tempo é apenas a apresentação inicial de três minutos; a contagem automática continua pendente. O início manual substitui essa linha pelo estado da partida.

## Hotbar da espera

Slots: 1 e 2 — Selecionar kit 1 e 2 (baús); 3 — Comprar kits (esmeralda); 5 — Kit Diário (livro encantado); 6 — Preferências do HG (comparador); 9 — Fila Automática (diamante). Os demais ficam vazios. Nomes, cores e descrição do diamante seguem a referência. Nesta etapa são apenas itens visuais, sem menus ou ações, substituindo a cama anterior.

## Comandos de partida

Permissão `wild.hg.room.admin` (OP):

- `/whg start`: inicia com os jogadores conectados, remove os itens de espera e muda os participantes para sobrevivência, mantendo suas posições no coliseu. Remove as cercas de madeira do coliseu para que cada jogador salte ao terreno. Sem jogadores, recusa; com apenas um, anuncia sua vitória imediatamente.
- `/whg dano`: alterna dano do ambiente (queda, lava, mobs etc.).
- `/whg pvp`: alterna ataques de jogadores, incluindo projéteis e TNT com origem em jogador. Independente do dano ambiental.

O início ativa a partida com dois minutos de invencibilidade; dano ambiental e PvP só são liberados quando esse período termina. Morte ou desconexão elimina o participante; o último vence. Eliminados voltam como espectadores após renascer. Durante a partida, participantes podem usar itens, organizar o inventário, construir, coletar e ter fome; as proteções da espera continuam fora da partida. A sala publica RUNNING/FINISHED e bloqueia novas entradas depois do início. A scoreboard passa a indicar o estado da partida.

A vitória desta base é anunciada no chat; kits e início automático ainda estão pendentes. Após encerrar, a sala retorna os jogadores ao lobby HG depois de 15 segundos e restaura o mapa para outra partida, sem reiniciar o processo. O contador da partida acompanha os dois minutos de invencibilidade.

A validação dos comandos inclui testes automatizados para sala vazia, vitória solo, eliminação, início duplicado e independência dos controles de dano/PvP.

## Sopa, estatísticas e vitória

Durante a partida, clicar com o botão direito segurando sopa recupera imediatamente até 7 pontos de vida (3,5 corações), limitado à vida máxima, e devolve uma tigela. Com vida cheia, a sopa não é consumida. Fora da partida, o item permanece protegido.

Uma morte causada por outro participante ativo soma uma kill ao atacante; a vitória soma uma win ao último sobrevivente, inclusive no início solo. As alterações usam `PlayerDataService.update` no perfil compartilhado, nos campos `stats.hg.hg-kills` e `stats.hg.hg-wins`, que já alimentam a scoreboard do lobby e os rankings. A scoreboard da sala também mostra os totais do jogador. Não há incremento duplicado após o encerramento. Nenhuma quantidade nova de XP foi definida: a leaderboard de XP continua lendo o XP já salvo do HG.

O vencedor é levado a uma plataforma de 6×6 blocos de bolo, com suporte de vidro. Os inventários, armaduras e itens no cursor são limpos antes da entrega de um mapa no slot 1 e um balde de água no slot 9 ao vencedor. Os dois itens não abrem menus nesta etapa. A área alterada pela comemoração é restaurada ao desligar o plugin.

## Rankings dentro da sala

O lobby e a sala usam as mesmas classes de leaderboard e pódio, em `shared-ui/hg`, com os mesmos dados compartilhados, dez páginas e top 100. As posições são salvas por servidor.

- `/whlb set <xp|kills|wins>`: posiciona a leaderboard na posição atual. Os tipos `clans` e `selector` também permanecem disponíveis, como no HG.
- `/whlb list` e `/whlb remove <id>`: lista ou remove um holograma.
- `/whnpc set <top1|top2|top3>`: posiciona cada NPC dos três maiores valores de XP, com a skin do jogador ou a skin padrão quando a posição estiver vazia.
- `/whnpc list` e `/whnpc remove <id>`: lista ou remove um NPC do pódio.

Permissões: `wild.hg.leaderboard` e `wild.hg.npc`, ambas padrão OP. As leaderboards da sala são atualizadas após a confirmação da gravação das estatísticas; os lobbies mantêm sua consulta periódica.

## Retorno e preparação automática

Após o anúncio de vitória, há 15 segundos de comemoração. Em seguida, todos os jogadores conectados, incluindo espectadores, têm seus dados preparados e recebem o pedido de retorno ao grupo de lobbies `return-server` (`hg` por padrão). O proxy escolhe um HG disponível. Enquanto alguém continuar conectado, a sala permanece encerrada e repete o pedido a cada cinco segundos; não restaura um mundo ocupado.

Quando todos saírem, o plugin aguarda a gravação dos dados, remove a comemoração, descarrega o mundo e avança para o próximo mapa da rotação. Copia o original correspondente da biblioteca. Ao terminar o último mapa, volta ao primeiro. Depois reconstrói a espera, carrega novamente os hologramas/NPCs salvos e reabre a sala. As posições da espera são transferidas para o mundo selecionado. Kills e vitórias não são apagadas. A próxima partida pode ser iniciada por `/whg start`.

Os originais ficam em `plugins/wild-hg-room/maps/<id>` e nunca são sobrescritos pelo jogo. A última versão jogada de cada mundo fica em `previous-arena-<nome-do-mundo>`, substituída ao restaurar esse mapa. Na inicialização, o mapa selecionado também é copiado novamente, cobrindo uma interrupção durante a partida. Cópias de arquivos executam em segundo plano; carregar/descarregar mundos e criar entidades executam no thread principal. Se a preparação falhar, a sala permanece indisponível e registra o erro.

Para trocar o original de um mapa, desligue a sala e atualize sua pasta na biblioteca. Não é preciso apagar templates nem mundos antigos. A contagem automática para iniciar continua pendente; os 15 segundos se referem ao encerramento.

Para produzir novos originais com árvores do Harvy e o mesmo estilo de terreno, use o [gerador separado com TerrainControl](terraincontrol.md). Cada seed produz um mapa diferente, exportado para esta mesma biblioteca; o coliseu continua sendo criado somente pelo nosso sistema.

## Saída do coliseu

Ao iniciar, os jogadores permanecem no coliseu e todas as cercas de madeira da estrutura, incluindo eventuais portões de cerca, são removidas como blocos de ar. Não há conversão de cercas em portões ou portinhas. Os demais materiais da construção são preservados, e as aberturas ficam protegidas contra bloqueio.

Após 30 segundos do início, participantes vivos que ainda não saíram são levados para fora da borda da saída mais próxima e recebem um impulso para cair em direção ao terreno. Não há sorteio de spawn nem teleporte para o chão do mapa. Quem já saltou não é movimentado novamente. A tarefa é cancelada ao encerrar ou restaurar a partida, e as cercas originais reaparecem com seus tipos e dados preservados. A invencibilidade existente protege a queda inicial.
