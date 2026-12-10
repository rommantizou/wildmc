# Salas de Duels

`wild-duels` contém o lobby, os NPCs e o editor de inventário. `wild-duels-room`
executa as partidas em backends separados, acompanhado de `wild-core`.
Cada backend configura uma modalidade em `mode`:

| Modalidade | `mode` | Entrada | Destino configurável no lobby |
| --- | --- | --- | --- |
| Gladiator | `gladiator` | `/gladiator` | `gladiator.server` |
| HG Simulator | `simulator` | `/simulator` | `simulator.server` |
| Digger | `digger` | `/digger` | `digger.server` |
| Fast Trap | `fast-trap` | `/fast-trap` ou `/fasttrap` | `fast-trap.server` |

Os destinos devem existir na configuração do proxy. Nomes de pastas e portas são
definidos por cada instalação. O mesmo JAR atende os quatro modos. As partidas
implementadas são 1v1; os painéis 2v2 não habilitam partidas de Duplas.

## Fluxo da partida

O backend prepara cópias dos mapas antes de receber jogadores, até
`<modo>.max-rooms` (8 por padrão), uma arena por vez. A entrada escolhe uma sala
pronta e prioriza um oponente aguardando. Após a limpeza, uma nova arena é
preparada. Os chunks permanecem carregados enquanto a sala existir.
Na inicialização ou lotação, uma entrada sem arena pronta retorna ao lobby.

A espera usa uma cama para retorno. O chat é bloqueado na espera e na contagem
com `&cO bate-papo no início da partida é desativado.`. Ao concluir a contagem,
os jogadores são teleportados para os pontos de combate e recebem seu layout
salvo no editor da modalidade, com armadura de ferro e sopa nas posições vazias.
O modo usa o kit padrão do próprio editor quando ainda não há layout salvo.

Gladiator, Digger e Fast Trap protegem os blocos originais; blocos colocados pelos
jogadores podem ser quebrados. Simulator permite quebrar também os originais
durante o combate. A espera e o pós-partida ficam protegidos em todos os modos.

Vitória, derrota e abandono atualizam `stats.duels.<modo>` no perfil do Core.
A winstreak aumenta na vitória e zera na derrota ou abandono em combate.
`<modo>.elo-per-win` define a transferência de ELO entre vencedor e perdedor.
Sair na espera não registra derrota. O resultado oferece inventários de batalha
somente para consulta, comemoração e retorno ao destino `lobby-server`.

## Cadastro e edição dos mapas

Coloque cada mundo original em uma pasta própria junto do arquivo do servidor,
contendo `level.dat` e `region/`. Não são distribuídos mapas no repositório.
Como OP, na sala da modalidade:

1. `/duelsmap editar <pasta>` abre o mundo original com gerador vazio.
2. `/duelsmap setspawn` marca a espera.
3. `/duelsmap setstart 1` e `/duelsmap setstart 2` marcam o combate.
4. `/duelsmap pos1` e `/duelsmap pos2` definem cantos opostos envolvendo a arena.
5. `/duelsmap salvar` grava o modelo para novas partidas.

Os pontos usam a posição dos pés, inclusive ao voar. Inclua fundo, paredes,
árvores e espaço acima dos spawns. O limite é 250.000 posições e 224 blocos
de altura. O modelo não aceita baús, placas ou outros blocos com dados próprios.
Os spawns precisam de chão e dois blocos livres, dentro da região.

`/duelsmap criar <modo> <id>` permite escolher um identificador antes de marcar.
Sem esse comando, o identificador deriva do nome da pasta. `/duelsmap mundo
<pasta>` continua como alternativa para abrir o editor; `/dulesmap` é alias.
A edição persiste ao reconectar. Use o comando de entrada da modalidade para jogar.

Modelos ficam em `plugins/wild-duels-room/<modo>-maps/<id>.arena`. As posições
ficam em `map-setup` no config. Salvar novamente substitui o modelo e invalida
cópias vazias anteriores; partidas com participantes continuam com a versão anterior.
Cada sala recebe um mundo `wild-<modo>-<uuid>` descartável, removido após o uso.
`wild-duels-staging` é carregado apenas quando necessário para recepção e retorno.

Simulator amplia a seleção quando há blocos nas faces ou até oito blocos além
delas, repetindo a busca até encontrar espaço vazio. Isso cobre partes conectadas
e próximas, sem garantir a inclusão de estruturas isoladas mais distantes.
Se ultrapassar o limite de volume ou altura, salvar é recusado. Os outros modos
preservam a seleção exata, como no Gladiator.

## Scoreboards

Os títulos são `GLADIATOR`, `HG SIMULATOR`, `DIGGER` e `FAST TRAP`, verde-escuro
em negrito. Na espera: mapa, jogadores em verde, estado, winstreak e domínio.
No combate, todos usam o layout do Gladiator: modo 1v1, cronômetro, jogadores
vermelho/azul com ping e winstreak pessoal. O tempo para no encerramento.

## Leaderboards da espera

No editor ou na espera, fique onde deseja o holograma e use:

```text
/duelslb set rating 1v1
/duelslb set winstreak 1v1
/duelslb list
/duelslb remove rating 1v1
```

`/wdlb` é alias; permissão `wild.duels.leaderboard` (OP). Os únicos tipos são
Rating e Winstreak. A apresentação usa Top 100 e dez páginas, com o estilo do HG.
Títulos seguem `<MODALIDADE> 1V1 RATING` ou `WINSTREAK`. Para painéis de Duplas,
use `2v2`. As posições são relativas à espera e ficam em `waiting-leaderboards`.
Podem ser configuradas em mapas já salvos, sem recapturar a região.

Os hologramas desaparecem no início do combate e na limpeza da sala. Dados são
consultados em segundo plano a cada 30 segundos. Solo lê `.elo` e `.winstreak`
em `stats.duels.<modo>`; Duplas lê `.duplas.elo` e `.duplas.winstreak`. Os dados
não são misturados. `team-size: 2` seleciona os painéis 2v2 para um futuro backend
de Duplas; não muda as regras atuais de combate 1v1.
