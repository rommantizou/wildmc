# Academy e treino de Damage

`wild-academy.jar` funciona no Academy-lobby e depende do Core. O módulo reúne os NPCs e menus de treino, edição de kits, estatísticas, comandos de rank e leaderboard Top 100 com seletor de Ranking, Kills e Max. Streak. Os menus das outras modalidades ainda dependem de suas regras de partidas.

## Configuração do Damage

Para selecionar o chão do Damage por blocos, use `/wdamage selecionar`. Clique com o botão esquerdo em cada bloco do chão que deve fazer parte da arena; o botão direito remove aquela coluna. Não há preenchimento automático entre os blocos: os recuos e espaços não marcados ficam de fora. As partículas mostram as bordas no nível do chão clicado. `/wdamage selecionar` novamente pausa os cliques, `/wdamage desfazer` remove o último bloco da seleção e `/wdamage limpar` descarta o rascunho. Defina `/wdamage saida` fora da área e use `/wdamage salvar` para ativar. Cada bloco selecionado cobre toda a coluna vertical, sem configurar altura. A seleção fica salva após reiniciar.

Para configurar o Damage por contorno, use `/wdamage ponto` em cada canto do contorno, na ordem, e `/wdamage salvar` para fechar a seleção. O polígono respeita recuos e áreas em L ou U. Use `/wdamage desfazer` para retirar o último ponto, `/wdamage limpar` para reiniciar a seleção e `/wdamage visualizar` para conferir o contorno com partículas. Para áreas retangulares, `/wdamage pos1` e `/wdamage pos2` continuam disponíveis. A seleção cobre toda a coluna vertical, sem comando de altura. Defina `/wdamage saida` fora da arena antes de salvar.

A configuração fica em `plugins/wild-academy/damage-arena.yml`. O treino começa automaticamente quando um jogador em sobrevivência entra na região; sair dela ou usar `/wdamage sair` encerra a sessão. Ao morrer, o jogador recebe um efeito de raio, retorna à saída e recupera seus itens anteriores. A morte conta na score, zera a sequência de abates e desconta 2 XP do ranking, permitindo saldo negativo. O chat mostra `Você morreu.` e `-2 XP` em vermelho. Os recordes ficam nos dados compartilhados do jogador.

## Comandos

| Comando | Uso |
| --- | --- |
| `/wsetlobby` | Define o spawn do Academy-lobby |
| `/wanpc set <modalidade>` | Posiciona um NPC do Academy |
| `/walb set` | Posiciona a leaderboard |
| `/walb set selector` | Posiciona o seletor separado |
| `/wdamage selecionar` | Inicia ou pausa a seleção de blocos do chão |
| `/wdamage ponto` | Adiciona um ponto ao contorno |
| `/wdamage pos1`, `/wdamage pos2` | Define os cantos de um retângulo |
| `/wdamage desfazer`, `/wdamage limpar`, `/wdamage visualizar` | Ajusta ou confere a seleção |
| `/wdamage saida`, `/wdamage salvar` | Define a saída e ativa a arena |
| `/wdamage info`, `/wdamage remover` | Consulta ou remove a arena |
| `/wdamage sair` | Encerra o treino atual |

A configuração administrativa da arena exige `wild.academy.damage.admin`. Mundos, regiões e posições pertencem à configuração local do servidor; estatísticas e XP ficam no banco compartilhado.

A implementação está em `wild-academy/src/main/java/br/com/wildmc/academy/damage`. Veja também [menus](menus.md), [entidades](entities.md), [persistência](persistence.md) e [organização dos pacotes](architecture.md).
