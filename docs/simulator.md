# HG Simulator

O Solo do NPC e `/simulator` enviam ao destino `simulator.server`. O backend usa
`wild-core` e `wild-duels-room`, com `mode: simulator`.

O fluxo de salas pré-prontas, contagem, sopa, resultado, ELO, winstreak,
inventários de batalha e retorno ao lobby é compartilhado com o Gladiator.
O inventário usa o layout próprio do Simulator, ou o template 6 quando não há
layout salvo. Estatísticas ficam em `stats.duels.simulator`.

Durante o combate, os participantes podem quebrar também os blocos originais.
Cada partida usa uma cópia descartável; o modelo é preservado. Espera e
pós-partida permanecem protegidos. Na captura, a seleção é ampliada para incluir
blocos próximos das bordas, dentro dos limites descritos no guia compartilhado.

A scoreboard usa o título `&2&lHG SIMULATOR`. A espera mostra mapa, jogadores/2
em verde, estado e winstreak. No combate, usa o mesmo layout do Gladiator.
As leaderboards são `HG SIMULATOR 1V1 RATING` e `HG SIMULATOR 1V1 WINSTREAK`.
Painéis 2v2 têm dados separados; partidas de Duplas ainda não estão disponíveis.

Veja [salas de Duels](duels-rooms.md) para cadastro, edição direta e leaderboards.
