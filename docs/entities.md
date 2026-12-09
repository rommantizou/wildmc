# NPCs, hologramas e leaderboards

`shared-platform` reúne a implementação de entidades visuais do Spigot 1.8.8. O módulo é incluído no JAR do Core. Lobby, Academy e HG usam suas classes pelo Core, sem instalar outro plugin nem carregar cópias dessa implementação.

## Responsabilidades

- `SharedEntities`: criação, visibilidade por jogador, carregamento de chunks, transições entre mundos e encerramento das entidades pertencentes a cada plugin.
- `PlayerNpc`: perfil e textura assinada, item na mão, nome oculto, texto e ação de interação.
- `Hologram`: linhas de texto independentes, atualização de metadados somente quando o texto muda e identificação da linha atingida.
- `NpcStore`: leitura e gravação dos IDs e posições no formato existente de configuração.
- `LeaderboardState`: categorias, resultados e paginação, sem depender de entidades ou banco.
- `LeaderboardDisplay`: apresentação do ranking e do seletor, com som e ações de clique.

O Core registra uma instância de `SharedEntities` no seu registro de serviços. Novos sistemas devem obter essa instância e informar seu próprio plugin como proprietário dos visuais. As chamadas que manipulam entidades são feitas na thread principal do servidor. Consultas ao banco permanecem fora dela; o resultado volta à thread principal antes de atualizar a apresentação.

## Interação e ciclo de vida

As entidades são enviadas por pacotes e não permanecem salvas no mundo. Um único interceptador de pacotes por jogador atende os cliques dos sistemas registrados. Pacotes de entidades que não pertencem à base continuam seguindo para o servidor normalmente.

Nos hologramas interativos, a mira é conferida contra o texto renderizado de cada linha, a até quatro blocos. O botão esquerdo e as duas variantes do botão direito do protocolo 1.8 executam a mesma ação configurada. Existe também tratamento do evento de animação para o clique esquerdo. A limitação de frequência impede ações duplicadas do mesmo clique.

Ao sair do alcance, trocar de mundo, descarregar chunks ou encerrar o plugin proprietário, os visuais são removidos para os respectivos jogadores. Ao retornar, são enviados novamente. Tarefas atrasadas de remoção do perfil na TAB não removem o perfil de uma exibição mais recente do NPC.

## Compatibilidade

Os comandos `/wnpc`, `/wanpc` e `/walb`, os IDs, posições, skins e configurações existentes são preservados. O seletor continua separado: alterna Ranking, Kills e Max. Streak e retorna à primeira página. A leaderboard mantém cem posições, distribuídas em dez páginas; clicar no seu texto avança a página.

A inicialização remove os ArmorStands antigos de leaderboard cujos UUIDs estavam registrados na configuração. UUIDs de chunks ainda não carregados continuam registrados até que esses chunks sejam carregados e a limpeza aconteça. Novos hologramas não adicionam UUIDs persistentes ao mundo.

`AcademyLeaderboardRepository` mantém as consultas e gravações do Academy separadas da apresentação. Não há criação automática de servidores de partidas nem de regras de minigames por este módulo.

## Validação

Os testes automatizados cobrem geometria do texto, interceptação de pacotes, IDs e posições dos NPCs, categorias e paginação. A validação de integração usa um Spigot 1.8.8 e banco isolados para conferir os pacotes reais de interação, exibição e remoção. O código NMS é específico de `v1_8_R3`; outras versões precisam de um adaptador próprio.

## Localização nas sources

A base está em `shared-platform/src/main/java/br/com/wildmc/platform/entity` e `leaderboard`. As integrações específicas ficam nos pacotes `npc` e `leaderboard` do Academy e HG, e no pacote `npc` do Lobby. Veja o [mapa dos pacotes](architecture.md).
