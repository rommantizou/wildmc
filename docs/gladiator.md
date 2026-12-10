# Gladiator

O lobby usa `wild-duels`: o botão Solo do NPC Gladiator e `/gladiator` pedem
a transferência ao backend `duels-room-1`. As partidas usam apenas Core e
`wild-duels-room`, em um backend separado configurado no proxy.
O lobby não cria mundos nem executa partidas. O editor continua no lobby; o Core
compartilha o layout salvo com o servidor de partidas.

O backend de partidas distribui os jogadores em salas de dois jogadores.
Após o segundo jogador entrar e a arena ficar pronta, o sistema aguarda um
segundo e mostra 1, 2, 3 na tela e no chat, uma vez por segundo. O combate
começa após a contagem, sem mensagem de confirmação. Cada sala recebe um mundo
temporário criado a partir de um mapa cadastrado. O inventário usa o layout salvo
em Editar inventário do Gladiator. Sem edição, usa o kit padrão do editor, com
armadura de ferro equipada.

## Cadastrar um mapa

Coloque cada mundo original em uma pasta junto do arquivo do servidor e use
`/duelsmap editar <pasta>` como OP. O comando carrega o original com gerador
vazio, encerra a participação na sala e abre a edição. Também é possível usar
o mundo principal com `/duelsmap editar`. Depois:

1. Na posição de espera, `/duelsmap setspawn`.
2. Na posição de combate do jogador 1, `/duelsmap setstart 1`.
3. Na posição de combate do jogador 2, `/duelsmap setstart 2`.
4. Nos cantos opostos da região completa, `/duelsmap pos1` e `/duelsmap pos2`.
5. `/duelsmap salvar`.

Não é necessário usar `criar`: a configuração usa automaticamente o mundo atual.
Os pontos são preservados no config.yml entre reinícios. As alterações passam a
valer para novas salas depois de salvar. A região deve incluir tanto a espera
quanto as posições de combate. Na espera, os jogadores recebem somente uma cama no slot 9 para voltar ao lobby.
Ao terminar a contagem inicial, eles são teleportados para as posições de combate
e recebem o kit salvo no editor, com a armadura equipada. As mensagens de entrada
e saída mostram o nick ofuscado e a quantidade de jogadores da sala.

`/dulesmap` também funciona como alias. Os comandos anteriores `criar`,
`spawn1`, `spawn2` e `mundo` continuam disponíveis.

A região deve incluir o piso, as paredes e o espaço de combate acima dos spawns.
Limite de 250.000 blocos, com até 224 blocos de altura. Baús, placas e blocos com
inventário não são aceitos no modelo. Os dois spawns precisam de chão e espaço
livre. O mapa é exibido como `Padrão` na scoreboard.

Os modelos ficam em `plugins/wild-duels-room/gladiator-maps/<nome>.arena`.
Para usar os mesmos modelos em outros servidores de partidas Duels, copie esses arquivos para
a mesma pasta neles e reinicie. Os mapas são sorteados entre os cadastrados.
Salvar novamente o mesmo nome substitui o modelo para novas partidas; as partidas
que já começaram continuam com o modelo anterior.

## Partida

Os blocos originais não podem ser quebrados. Blocos colocados durante o duelo
podem ser quebrados pelos participantes. Explosões, fogo e pistões não destroem
a arena. Cada partida usa uma cópia descartável; o modelo original é preservado.

Vitória e derrota atualizam `stats.duels.gladiator` no perfil do Core.
Vitória aumenta a winstreak; derrota e abandono durante combate zeram a sequência.
O vencedor recebe 10 ELO e o perdedor perde os mesmos 10 pontos (`gladiator.elo-per-win`).
A pontuação é assinada: não há piso zero que elimine parte da perda e altere a
transferência. As mensagens e o título de vitória usam as cores dos dois times.
Links no resultado abrem cópias dos inventários, capturadas antes de limpar os
itens e entrar no modo de observação. Os inventários são somente leitura e limitados
aos participantes; podem ser consultados no backend por cinco minutos.
Sair enquanto aguarda não registra derrota. `/l`, `/lobby`, `/hub` e
`/gladiator sair` retiram o jogador da sala e restauram o inventário anterior.
Após a vitória, ambos ficam em observação em Survival até terminar o último áudio dos fogos
(133 ticks, aproximadamente 6,65 segundos), e então retornam ao lobby.
`gladiator.post-match-seconds` continua sendo usado apenas em encerramentos sem vencedor. As partidas não têm limite de tempo: continuam até uma eliminação ou desistência. O limite de salas simultâneas por backend é configurado em
`gladiator.max-rooms` (8 por padrão).

Os comandos de retorno transferem para o grupo de lobbies `duels` pelo proxy.
O destino pode ser alterado em `lobby-server` no backend. No lobby, o destino das
partidas é `gladiator.server` (padrão `duels-room-1`). O proxy precisa ser reiniciado
para carregar o novo destino. Inicie também o backend pelo procedimento de sua instalação. Instalar os JARs não cadastra automaticamente uma arena.

Durante a espera, a tab mostra o nick ofuscado. No início do combate, o nick é
revelado. O ELO aparece em uma linha abaixo da nametag, com o valor branco e
`ELO` amarelo, usando `stats.duels.gladiator.elo` do perfil. A tab não mostra ELO.
A scoreboard de combate mostra modo 1v1, tempo desde o início, os dois
jogadores em vermelho/azul com ping atualizado por segundo e a winstreak pessoal.
O cronômetro para no fim da partida. Ao sair, a tab anterior é restaurada.

## Mundos e inventário

O mundo principal é usado para configurar o modelo. Jogadores de partidas entram
pelo `PlayerSpawnLocationEvent` em `wild-duels-staging`, um mundo void próprio,
e aguardam ali somente durante a preparação da cópia. Não são usados os pontos
antigos de playerdata ou o spawn aleatório do mundo principal. O modo de edição
continua disponível com `/duelsmap editar`.

Cada arena usa um gerador void que também atende chunks futuros, sem estruturas
ou populadores de terreno. Após a colagem, a iluminação dos chunks é recalculada
antes de liberar o teleporte. Durante a partida, transferências para outros
mundos são bloqueadas; sair explicitamente restaura o inventário na recepção e
solicita a transferência ao lobby pelo proxy. O mundo principal não é usado como
destino de retorno da partida. As cópias são descarregadas e excluídas quando vazias.

No início, posições vazias do layout recebem uma sopa cada, preservando os itens
e suas posições. O backend registra receitas de tigela com cacau ou cacto; a
receita vanilla de cogumelos permanece disponível. Craft e shift-click funcionam
durante o combate. Na tab das partidas, as tags ficam ocultas. Os nicks ficam cinza e ofuscados
na espera; ao iniciar, aparecem em vermelho ou azul conforme o time. O ELO
continua abaixo da nametag.

A fome fica bloqueada na espera e na partida, com comida e saturação completas.

Sons reproduzidos da referência: ORB_PICKUP (tom 1) na entrada, CLICK (tom 2)
em cada número da contagem e NOTE_PLING (tom 1) no início. A vitória gera seis
fogos verdes junto do vencedor, um por segundo, com efeito de bola, rastro e
sem cintilação. Os foguetes detonam após sete ticks; seus sons são nativos,
sem sobrepor lançamentos e explosões manuais. Sons de resultado param para quem sair da sala e após a limpeza
do mundo; não são adicionados a partidas sem vencedor.

Os foguetes de celebração param quando o vencedor sai. Entidades pendentes são
removidas antes de descarregar a arena.

O título de vitória usa letras em negrito e a sequência de cores amarela, dourada
e branca da referência, incluindo o brilho que percorre as letras. Ele não
desaparece durante a celebração e é removido ao sair. A duração do retorno e os
fogos compartilham os mesmos tempos: o retorno aguarda tanto o fim do último
som de lançamento quanto o fim do som da última explosão.

## Observação após o resultado

O pós-partida usa Survival com voo permitido e ativado, preservando corações e
fome na tela. A vida e a comida ficam cheias. Dano, ataques (inclusive contra
entidades), interações, alterações na arena, coleta e descarte de itens ficam
bloqueados. A bússola no slot 1 abre a seleção dos inventários da batalha,
somente para consulta; a cama no slot 9 retorna ao lobby. Os links no chat
continuam funcionando. Ao sair, o modo e a permissão de voo anteriores são
restaurados. O título, os fogos e o retorno sincronizado com o áudio continuam
ativos durante esse modo.

Na espera, no combate e no pós-partida, bater em um bloco protegido mostra bedrock somente
para esse jogador. O bloco original é restaurado visualmente ao soltar o clique,
trocar de alvo, começar o combate ou sair da sala. O mundo nunca é alterado por
esse efeito. A liberação do clique é reconhecida pelos pacotes de escavação do
Minecraft, sem manter uma substituição real na arena.

Durante o combate, o efeito visual de bedrock é aplicado somente aos blocos
originais protegidos; blocos colocados pelos participantes continuam quebráveis.

Os NPCs e menus do Duels consultam o total publicado pelos servidores de partidas a cada segundo, separado por modalidade e tamanho de equipe. Registros sem atualização por dez segundos deixam de contar. O seletor de mapas permanece apenas visual.


## Salas antecipadas

O backend prepara as salas ao iniciar, até `max-rooms`, uma cópia por vez.
Jogadores entram somente em arenas prontas, priorizando uma sala com oponente
aguardando. Uma sala consumida é reposta automaticamente após sua limpeza.
Os chunks das arenas permanecem carregados, inclusive enquanto vazias.
Salvar um mapa invalida suas cópias vazias anteriores e prepara novas cópias;
salas com participantes continuam com a versão anterior.
Durante a preparação inicial ou lotação, uma entrada sem arena pronta retorna
ao lobby, sem colocar o jogador numa arena em construção.


## Comandos e sistemas compartilhados

Veja [salas de Duels](duels-rooms.md) para o fluxo atualizado de edição direta,
bloqueio de chat na espera e `/duelslb` (Rating e Winstreak). No Gladiator, os
painéis têm títulos `GLADIATOR 1V1 RATING` e `GLADIATOR 1V1 WINSTREAK` e somem
quando o combate começa. Há suporte de apresentação separado para 2v2.
