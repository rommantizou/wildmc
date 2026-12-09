# Lobby do HG

`wild-hg.jar` é um plugin Spigot 1.8.8 dependente do Core. Implementa somente o lobby do HG; partidas, Scrim e eventos ainda não estão implementados.

## Servidores

A instalação local tem cinco backends, com o mesmo plugin e banco do Core:

| Pasta | Destino no proxy | Porta |
| --- | --- | --- |
| HG/HG-1 | hg | 25575 |
| HG/HG-2 | hg-2 | 25576 |
| HG/HG-3 | hg-3 | 25577 |
| HG/HG-4 | hg-4 | 25578 |
| HG/HG-5 | hg-5 | 25579 |

Cada pasta tem seu `iniciar.bat`, título de console, configuração e ID próprios. Os mundos não são copiados do Lobby principal: coloque o mapa do HG em cada servidor antes de definir o spawn e os NPCs. Os arquivos privados de conexão ficam apenas nas pastas dos servidores.

Na bússola e no NPC HG do Lobby principal, `hg` é a entrada do grupo. O proxy embaralha os destinos permitidos `hg` a `hg-5` e testa quais estão disponíveis. O relógio permite escolher um HG específico; se estiver desligado, mostra `Esse lobby está desligado.`. O grupo de HG não participa da escolha dos lobbys principais após o Login.

## Comandos

| Comando | Ação | Permissão |
| --- | --- | --- |
| `/wsetlobby` | Define o spawn do HG atual | `wild.hg.setspawn` |
| `/whnpc set <scrim\|hg\|eventos\|top1\|top2\|top3>` | Cria um NPC na posição atual | `wild.hg.npc` |
| `/whnpc list` | Lista IDs e tipos | `wild.hg.npc` |
| `/whnpc remove <id>` | Remove o NPC pelo ID | `wild.hg.npc` |
| `/wbuild` | Alterna o modo de construção administrativo | `wild.hg.build` |
| `/fly` | Alterna o voo | `wild.hg.fly` ou acesso VIP/staff pelo Core |

`/wnpc` é alias de `/whnpc` no HG. Os NPCs de modalidades usam a base compartilhada do Core, com IDs e posições persistidos, título verde escuro em negrito e `0 jogando` amarelo. Enquanto as modalidades não existem, o clique mostra `Em breve.`. As texturas assinadas podem ser configuradas em `npc-textures.<scrim|hg|eventos>.value` e `.signature`.

## Hotbar e proteções

- Bússola no slot 1 e perfil no slot 2.
- Visibilidade no slot 8 e relógio no slot 9.
- O relógio tem quatro linhas e cinco opções nas posições 12 a 16: cinza nos outros HGs e verde claro no atual.
- Os itens não podem ser movidos ou descartados.
- O controle de visibilidade usa os mesmos dados do Core e continua mostrando staff e criadores autorizados.
- Dano, fome, nascimento de mobs, chuva, trovoadas, explosões e fogo são bloqueados. O horário é mantido de dia.
- Construção e interações são protegidas; `/wbuild` permite a edição administrativa sem liberar dano ou fome.
- Spawn de entrada, respawn e retorno do void usam a posição salva.

Hotbar, visibilidade, seletor de lobbies e proteções estão em `shared-ui`, compartilhados com o Lobby principal. O prefixo, número e nome dos lobbys são configuráveis sem mudar o comportamento padrão dos cinco lobbys principais.

## Leaderboards

Use `/whlb set <clans|xp|kills|wins|selector>` para criar cada holograma na posição atual. `/whlb list` mostra os IDs e `/whlb remove <id>` remove um holograma. A permissão é `wild.hg.leaderboard`.

CLANS, HG XP, HG KILLS e HG WINS exibem até 100 posições em dez páginas. Clicar nas linhas avança a página; posições vazias mostram `&c...`. O seletor separado alterna HG Mix e Scrim, deixando o modo ativo verde e o outro cinza. A troca atualiza os quatro rankings, volta à primeira página e é salva no servidor HG atual.

Os dados são consultados fora da thread principal a cada 30 segundos. XP, kills e wins usam o namespace `profile`, nas chaves `stats.hg.hg-xp`, `hg-kills`, `hg-wins` e suas equivalentes `scrim-*`. As partidas futuras devem alimentar essas mesmas estatísticas.

O ranking CLANS lê a projeção `wild_hg_clan_ranking` (`clan_id`, `clan_name`, `mode`, `points`). Como o sistema de clans ainda não foi implementado, permanece vazio até receber dados reais. O seletor não é um ranking paginado.

## Validação

A base anterior ao pódio passou por 100 testes automatizados; os dois casos do pódio elevaram a suíte a 102. Os rankings também foram verificados em Spigot 1.8.8 com 105 perfis de teste: limite de 100 posições, dez páginas, cliques nas 48 linhas dos rankings e nas quatro linhas do seletor, alternância HG/Scrim e persistência após reiniciar. O teste isolado em Spigot 1.8.8 verificou os slots, bloqueios, alternância de fly, menus, opções no relógio, visibilidade, spawn após reconectar e as três variantes de clique nos três tipos de NPC. A integração com o proxy também conferiu a entrada por outro HG com o HG principal desligado, a mensagem do relógio para um destino desligado e a volta ao Lobby principal pela bússola.

## Localização nas sources

O código fica em `wild-hg/src/main/java/br/com/wildmc/hg`: `npc` para os NPCs, `scoreboard` para a score e `leaderboard` para os rankings e seletor de modo. Veja o [mapa dos pacotes](architecture.md).

## Pódio Top XP

`/whnpc set top1`, `top2` e `top3` posicionam o primeiro, segundo e terceiro lugares na posição e direção atuais. Cada lugar pode ser posicionado uma vez por servidor. Os IDs aparecem em `/whnpc list` e são removidos com `/whnpc remove <id>`, com a mesma permissão `wild.hg.npc`.

O pódio usa os três maiores valores positivos de `profile/stats.hg.hg-xp`, da mesma consulta que alimenta a leaderboard. Empates seguem nome e UUID. A atualização acontece a cada 30 segundos e não muda ao selecionar Scrim no holograma de modo.

O primeiro lugar é verde, o segundo amarelo e o terceiro vermelho. Acima de cada NPC aparecem a posição, o nome e `EXP: <quantia>`. Posições sem jogador mostram `...`, EXP zero e a textura assinada de `podium.empty-skin`, distribuída em `src/main/config/config/podium.yml`.

A skin atual do jogador conectado tem prioridade. Para jogadores ausentes, são usadas as skins personalizadas ou iniciais persistidas no Core; perfis premium sem textura salva podem ser consultados no serviço de sessão da Mojang. Consultas externas acontecem fora da thread principal. O cache fica em `plugins/wild-hg/podium-skins.yml`; na indisponibilidade do serviço, o NPC preserva a textura em cache ou usa a textura padrão. Somente mudanças de jogador ou de textura recriam o NPC; mudanças de EXP apenas atualizam o texto.

A implementação do pódio está em `wild-hg/src/main/java/br/com/wildmc/hg/podium`, separada dos NPCs de modalidades e usando a mesma base de entidades do Core. O pódio não implementa progressão ou partidas de HG; essas modalidades deverão alimentar as estatísticas compartilhadas.
A validação do pódio em Spigot 1.8.8 verificou a assinatura da textura padrão nos três NPCs, a ordenação de jogadores por XP, skins iniciais e personalizadas, retorno ao padrão quando uma posição fica vazia, atualização sem corpos duplicados e reconexão. Os testes automatizados também cobrem a associação entre UUID, EXP e skin, além de skins ausentes ou inválidas.

Uma reinicialização real do servidor isolado também confirmou os IDs, o ranking e o cache de texturas. Remover um lugar pelo ID e posicioná-lo novamente não deixou corpos extras.

Os caminhos de instalação seguem o [mapa da Network](network.md) e `config/network-servers.json`.
