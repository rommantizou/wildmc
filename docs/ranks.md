# Ranks e XP por modalidade

HG e Academy usam o mesmo catálogo `RankCatalog` do Core, com os nomes, cores, símbolos, divisões e limites que o Academy já utilizava. O progresso é independente: HG salva em `wild_hg_ranks.xp`; Academy mantém `wild_academy_leaderboard.ranking`. São tabelas diferentes no mesmo banco MySQL.

| Rank | Símbolo | XP mínimo por divisão |
| --- | --- | --- |
| Bronze | ☆ | I: 0; II: 30; III: 70; IV: 87; V: 103 |
| Silver | ✶ | I: 120; II: 190; III: 280; IV: 320; V: 360 |
| Gold | ✷ | I: 400; II: 550; III: 750; IV: 834; V: 917 |
| Platinum | ❖ | I: 1.000; II: 1.350; III: 1.800; IV: 2.017; V: 2.234 |
| Emerald | ✦ | I: 2.450; II: 3.200; III: 4.300; IV: 4.900; V: 5.500 |
| Diamond | ✹ | I: 6.100; II: 7.500; III: 9.900; IV: 10.934; V: 11.967 |
| Master | ❀ | I: 13.000; II: 17.000; III: 22.500; IV: 25.000; V: 27.500 |
| Champion | ❂ | I: 30.000; II: 50.000; III: 100.000 |

## Comandos dos jogadores

- `/rank` e `/ranking`: mostram o rank, o XP e a posição na modalidade atual.
- `/ranklist`: mostra a lista de ranks e divisões.

Estes comandos existem no lobby e na sala de partida HG, além do Academy. No HG, consultam somente o XP do HG; no Academy, somente o XP do Academy. Jogadores com XP zero continuam recebendo a mensagem inicial de rank desconhecido, como no Academy anterior.

O distintivo de rank é atualizado a cada dois segundos, em consulta assíncrona. Ele aparece nas equipes da scoreboard e no chat. A tag de clan permanece separada, cinza, e não é acrescentada às mensagens. A composição de rank e clan respeita o limite de 16 caracteres da equipe do Minecraft 1.8.

## Definir XP

O comando administrativo é fornecido pelo Core em qualquer backend:

```text
/setxp hg Jogador 1000
/setxp academy Jogador 400
/removexp hg Jogador 250
/removexp academy Jogador 100
```

Permissão: `wild.xp.set`, padrão OP. O modo é obrigatório. `/setxp` define o total; `/removexp` (alias `/tirarxp`) subtrai a quantidade e limita o resultado a zero, sem valores negativos. A remoção usa transação e bloqueio do registro para não perder ganhos simultâneos de XP. Aceita inteiro entre zero e `9223372036854775807`, rejeitando negativos, frações e estouro. O jogador precisa ter entrado na network ao menos uma vez. Os comandos também funcionam com jogadores offline ou em outro servidor.

Alterar XP no HG não altera Academy, nem XP de Scrim, kills, wins, coins ou clans. Alterar XP no Academy mantém `max_streak` e as demais estatísticas. Consultas de rank leem o valor já confirmado no banco. Distintivos, leaderboard de XP e pódio HG consultam a tabela própria a cada dois segundos. A consulta rápida de XP é independente dos perfis de estatísticas, para não depender de valores antigos em YAML. Os demais hologramas individuais mantêm seu intervalo normal de atualização.

## Ganho e preservação dos dados

Kills válidas de participantes na partida HG concedem 10 XP ao atacante, assim como o ganho padrão por kill do Academy. O valor pode ser ajustado em `ranks.xp-per-kill` no `config.yml` da sala HG. Zero desativa a recompensa. A vitória continua registrando a win, sem uma recompensa adicional de XP definida nesta etapa. O XP de clan continua zero e independente dos ranks individuais.

No Academy, os ganhos e a penalidade do treino de Damage continuam usando suas rotinas e tabela existentes. A nova definição administrativa é compatível com essas atualizações incrementais.

O XP antigo do HG em `profile.stats.hg.hg-xp` é importado para a tabela própria na primeira ativação, com registro em `wild_rank_migrations`. A migração não sobrescreve registros já definidos nem restaura XP antigo sobre uma definição posterior para zero. O perfil original é preservado. A leaderboard de XP e o pódio HG passam a ler `wild_hg_ranks`, inclusive quando o jogador ainda não tem um perfil de estatísticas.

O catálogo é único no Core; os antigos valores `ranks.thresholds` gravados no arquivo do Academy não são mais usados para criar uma lista divergente por modalidade.

## Validação e instalação

Os testes conferem limites e símbolos do catálogo, isolamento entre tabelas, definição e persistência do XP, preservação do recorde do Academy, migração idempotente do XP antigo, posições por modalidade, ganho por kill e proteção contra estouro. A composição de rank e clan é testada para todas as faixas de XP, mantendo o clan fora do chat.

Atualize o Core nos backends e os plugins Academy, HG e HG Room. Reinicie os servidores ligados para carregar a atualização. A criação de tabelas é automática; a importação e as consultas dos comandos executam em segundo plano.
