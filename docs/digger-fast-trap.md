# Digger e Fast Trap

Os dois modos usam o mesmo motor de partidas 1v1 do Gladiator: arenas pré-prontas,
edição de mapas, contagem, proteção dos blocos originais, sopa, resultado, ELO,
winstreak, inventários de batalha, comemoração e retorno ao lobby.

Configure `mode: digger` ou `mode: fast-trap` no backend. Cada modo usa seus
próprios modelos, estatísticas e layout salvo no editor de inventário do lobby.
Os kits padrão correspondem aos templates 4 (Digger) e 0 (Fast Trap).
Os títulos da scoreboard e das leaderboards são DIGGER e FAST TRAP.

Entradas pelo Solo dos NPCs ou `/digger` e `/fast-trap` (alias `/fasttrap`).
Configure `digger.server` e `fast-trap.server` com destinos existentes no proxy.
O backend precisa somente dos JARs `wild-core` e `wild-duels-room`.

Consulte [salas de Duels](duels-rooms.md) para comandos de mapas, leaderboards,
permissões, estatísticas e limites. As pastas e portas são escolhidas por cada instalação.
