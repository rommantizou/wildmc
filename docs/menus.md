# Menus e configurações

## Componentes compartilhados

`shared-platform` é incluído no Core. Sua classe `MenuItems` centraliza a criação dos itens usados nos menus de perfil, seletor de jogos, loja e Academy. As sobrecargas mantêm material, quantidade, durabilidade, nome e lore. O contador visual de jogadores também fica nessa classe, pois o protocolo 1.8 precisa preservar a quantidade zero no ItemStack nativo. O contador cria uma cópia e não altera o item original.

Não é necessário instalar outro plugin. Lobby, Academy e HG dependem da mesma base disponibilizada pelo Core.

## Responsabilidades dos menus

Os menus continuam responsáveis por títulos, slots, navegação e ações próprias. Seus InventoryHolders identificam a tela e o contexto de retorno; a identificação não depende de comparar títulos. O editor de kits continua permitindo movimentação somente nos espaços destinados ao kit e mantém o retorno ao menu que abriu o editor.

`ProfileCatalog` reúne preferências, skins e cores do perfil. `ArenaBuildCatalog` reúne nomes, ícones e descrições dos kits de Arena Build. Esses catálogos não leem nem gravam dados dos jogadores. As preferências e seleções continuam usando o serviço compartilhado de dados.

`ShopMenus` cuida da navegação e das sessões de compra. `ShopQrDisplay` cuida da imagem por jogador, do mapa identificado por NBT, da proteção contra movimentação e descarte, e da remoção na aprovação, saída, morte, mudança de mundo ou encerramento do plugin. A geração e aprovação de pagamentos continuam no serviço de loja do Core.

## Destinos e contadores

`ServerDirectory` lê as configurações do plugin proprietário através de um fornecedor, acompanhando uma eventual substituição do objeto de configuração por `reloadConfig()`.

| Chave | Uso | Padrão |
| --- | --- | --- |
| `game-servers.<modo>` | Destino do seletor de jogos | Nome do modo; Academy usa `academy-lobby` |
| `npc-servers.<modo>` | Destino do NPC do Lobby | Nome do modo; Academy usa `academy-lobby` |
| `mode-worlds.<modo>` | Mundo usado no contador local do Academy | Nome do modo nos menus; sem mundo nos NPCs |

Os destinos do seletor e dos NPCs permanecem independentes. Um destino de servidor em branco ou de tipo inválido usa o padrão. Nomes recebem `trim()`. Um mundo explicitamente vazio mantém a contagem desativada; mundo inexistente resulta em zero jogadores. A classe não procura servidores remotos: a contagem da network continua usando as respostas do proxy.

O menu do Damage e o treino usam a mesma validação de `DamageSettings`. Frequências não finitas usam 0,5 segundo, frequências finitas ficam entre 0,1 e 1,5 segundo, e o nível fica entre zero e cinco. A leitura não regrava as preferências armazenadas.

Os modelos de configuração continuam em `src/main/config`, com as mesmas chaves. Esta etapa não move configurações privadas dos servidores para as sources.

## Validação

Os testes automatizados verificam padrões, destinos independentes, configuração substituída, mundos vazios e limites do Damage. A integração em Spigot 1.8.8 verifica metadados e contadores dos itens, preferências, aliases, botões de retorno, seleção de kits e o ciclo do mapa do Pix com dados simulados. Essa simulação não realiza cobrança nem comprova a integração com Mercado Pago.

## Localização nas sources

Os componentes compartilhados estão em `shared-ui/src/main/java/br/com/wildmc/shared/ui/profile` e `navigation`. Menus do Academy ficam em `academy/menu` e `academy/damage`; a loja visual fica em `lobby/shop`. Veja o [mapa dos pacotes](architecture.md).

## Menu do NPC Walls

O NPC Walls do Lobby abre um menu de três linhas chamado `Walls`. Solo, Duplas, Trios e Quartetos ficam nas posições 11, 13, 15 e 17, com picaretas de diamante em quantidades de 1 a 4. Os nomes são verdes, a chamada para jogar é amarela e a contagem de jogadores é cinza. Os demais slots permanecem vazios; os itens não podem ser retirados ou movidos.

Os destinos são configurados em `walls-servers.solo`, `.duplas`, `.trios` e `.quartetos`. Os padrões são `walls-solo`, `walls-duplas`, `walls-trios` e `walls-quartetos`. As contagens vêm do proxy e são consultadas ao abrir o menu e a cada cinco segundos. A seleção usa a ponte `wild:connect`, que informa `O servidor <nome> está desligado.` quando o destino não está disponível.

O modelo público está em `wild-lobby/src/main/config/config/walls-servers.yml`; a implementação fica em `wild-lobby/src/main/java/br/com/wildmc/lobby/menu/WallsMenu.java`. Este menu não cria servidores nem partidas de Walls: os destinos precisam existir na configuração do proxy.
A validação isolada em Spigot 1.8.8 conferiu os três tipos de clique no NPC, os 27 slots, nomes e lores com cores no NBT, as quantidades fixas, atualizações das quatro contagens, cancelamento de movimentação e os quatro pedidos de transferência.


## Organização dos itens do lobby

No Lobby, HG, Duels e Academy, os itens de acesso podem ser movidos pelo inventário pessoal usando cliques, arraste, Shift ou teclas numéricas. Crafting, slots de armadura e transferência dos itens para outros menus continuam bloqueados. As ações dos itens dependem de sua identificação, não da posição na hotbar. Ao entrar ou renascer, cada plugin entrega a disposição padrão; esta mudança não salva uma preferência de layout.

Nos lobbys que oferecem visibilidade, o corante acompanha a posição escolhida e pode permanecer no cursor durante a reorganização, sem ser recriado no slot original. A alternância tem cooldown de três segundos, com aviso vermelho `Aguarde <tempo>s para fazer isso novamente.`. Tentativas durante a espera não alteram a visibilidade nem reiniciam o prazo. A regra de manter staff e criadores visíveis permanece ativa.

A validação em Spigot 1.8.8 cobriu movimentação real por clique, Shift, teclas numéricas e arraste, os cinco itens específicos do Academy, uso do perfil após movê-lo, bloqueio de descarte e transferência para menus, corante no cursor sem duplicação e liberação da visibilidade após o cooldown.
