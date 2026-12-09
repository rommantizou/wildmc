# Loja de ranks

## Acesso e NPC

`/loja` (alias `/shop`) abre a loja. `/wnpc set loja` cria um NPC jogador na posição atual, com a mão vazia. `/wnpc list` mostra os IDs e `/wnpc remove <id>` remove o NPC. A permissão de gerenciamento é `wild.lobby.npc`.

A posição e o ID são salvos no `config.yml` do Lobby. A textura assinada pode ser configurada em `npc-textures.loja.value` e `npc-textures.loja.signature`, como nos demais NPCs.

## Interface reproduzida

O menu `Loja: Ranks` tem 54 espaços. As abas Ranks, Clan Tags, Medalhas e Meus pedidos ficam nos espaços 2, 3, 4 e 8. A faixa de vidro ocupa a segunda linha e destaca a aba atual. Native, Wild e Savage ficam nos espaços 30, 32 e 34, com papéis de benefícios na linha abaixo. A contagem de espaços começa em 1.

Ao clicar no rank, aparecem seus três planos. Native custa R$ 14,99 / 24,99 / 34,99; Wild R$ 24,99 / 39,99 / 49,99; Savage R$ 34,99 / 54,99 / 74,99. Native e Wild usam 30 dias, 90 dias e vitalício. Savage usa 30, 90 e 180 dias. Esses são os valores observados na referência, editáveis antes de ativar a loja.

Os papéis abrem livros com os benefícios observados: Native tem uma página; Wild e Savage têm duas, com navegação e um `(X)` que retorna à loja. A abertura usa um livro temporário apenas no cliente, sem substituir itens reais.

A aba Clan Tags apresenta cinco produtos vitalícios nos espaços 30–34: Emerald (R$ 14,99), Sapphire (R$ 19,99), Diamond (R$ 19,99), Ruby (R$ 24,99) e Amethyst (R$ 29,99). Todos seguem para o fluxo de compra. Medalhas reproduz a referência vazia, com uma barreira e `Não há produtos disponíveis :(`, sem inventar itens à venda.

O fluxo segue para código de apoiador e método Pix. A opção de usar código abre uma bigorna com `Insira seu cupom...`; o jogador renomeia o papel e confirma no espaço de resultado. Os códigos válidos e seus descontos são configurados em `supporters`. O item inferior mostra o produto e o total. A seta volta à etapa anterior. Os textos de benefícios reproduzem a referência: não implementam, por si só, clans, eventos, `/nick`, medalhas ou cosméticos.

Meus pedidos consulta somente os pedidos do próprio UUID, com paginação de 27 registros e estados de carregamento e erro. Sem registros, mostra `Seu carrinho está vazio.`, conforme a referência. Não houve pedidos existentes na conta de referência para copiar sua apresentação preenchida: os detalhes preenchidos mostram os dados reais do banco local.

## Ativar Mercado Pago

As cobranças vêm desativadas. O Core cria `plugins/wild-core/shop.yml` na primeira inicialização. Para ativar:

1. Configure sua credencial privada na variável de ambiente `WILD_MERCADO_PAGO_TOKEN` do processo Java. Como alternativa, preencha `mercado-pago.access-token` no arquivo local. Não publique esse arquivo com credenciais.
2. Revise `products`, preços, durações e benefícios. Configure códigos opcionais em `supporters`, com código como chave e percentual de desconto como valor, entre 0 e 99.
3. Altere `enabled` para `true` e reinicie os servidores que oferecem a loja.

O jogador escolhe Pix e vai diretamente para `Compra: Carregando...`, com a animação de nove vidraças, sem pergunta de e-mail e sem uma confirmação adicional no jogo. A API do Mercado Pago continua exigindo o e-mail do comprador: em produção, configure dados reais previamente cadastrados em `customer-emails`, usando o UUID como chave e o e-mail como valor. Sem esses dados, a cobrança de produção não é criada; o plugin não inventa um endereço para o jogador. A conta recebedora deve estar habilitada para Pix.

Em homologação, `mercado-pago.test-payer-email` contém o dado oficial `test_payer@example.com`. Ele só é usado automaticamente após `/users/me` confirmar a tag `test_user` da conta. A configuração padrão `mercado-pago.api: orders` utiliza `/v1/orders`; o teste oficial envia `first_name: APRO` apenas para esse pagador de homologação e uma conta de teste confirmada. O Mercado Pago aprova automaticamente essa transação simulada, sem transferência real.

Em 06/12/2026, a credencial fornecida foi recusada em `/v1/payments` com HTTP 401, causa 7 e `Unauthorized use of live credentials`, mas funcionou na API nova de Orders. Foi criado um pedido de sandbox de R$ 14,99 com QR Code; a consulta posterior confirmou `processed/accredited` e total pago simulado de R$ 14,99. Essa é a evidência da migração, e não um pagamento real. Para compatibilidade com integrações antigas, `mercado-pago.api: payments` preserva o formato anterior; IDs numéricos existentes continuam sendo consultados por `/v1/payments`.

O pagamento é criado com validade de 35 minutos, incluindo margem sobre o mínimo de 30 minutos da API. Ao receber a resposta, o carregamento fecha e um mapa de QR Code ocupa o terceiro slot da hotbar, como observado na referência. Se esse espaço estiver ocupado, usa outro espaço livre sem substituir itens. O mapa tem identificação NBT e bloqueios de movimentação, descarte e colocação em molduras; a imagem é renderizada por comprador. Ele permanece ao trocar de slot e abrir inventários. Sair, mudar de mundo, morrer, desligar o plugin ou atingir a validade remove o mapa temporário. O chat também oferece o ticket oficial e Pix Copia e Cola.

Falhas HTTP agora registram o status e os códigos de causa no console, sem registrar token, e-mail ou o corpo completo da resposta. Erros definitivos de cliente não são repetidos automaticamente e o pedido fica marcado como falho. Um HTTP 401 gera uma mensagem de autenticação apropriada no jogo.

## Pedidos e entrega

O Core mantém os pedidos em `wild_shop_orders` e as tags adquiridas em `wild_shop_ranks`, no MySQL compartilhado. Consultas e HTTP rodam fora da thread principal, em uma fila dedicada. Os Lobbys leem os ranks a cada 15 segundos.

Cada pedido usa uma referência e chave de idempotência únicas, preservadas nas tentativas de HTTP. Pedidos cuja resposta se perdeu são procurados pela referência no Mercado Pago. A confirmação consulta a API autenticada e confere ID, referência, moeda BRL, método Pix, valor e ambiente antes de entregar. A transação SQL bloqueia o pedido e marca sua entrega para impedir duplicação entre servidores.

Após aprovação, a tag adquirida e as inferiores ficam disponíveis em `/tag` em todos os servidores com Core atualizado. Renovações somam a duração ao prazo restante; vitalícios permanecem sem expiração. A seleção visual da tag continua seguindo o sistema de tags existente. Outros plugins podem consultar `ShopService.hasRank` para aplicar benefícios. Permissões externas e os benefícios ainda não implementados não são concedidos automaticamente.

Compras de clan tags registram desbloqueios permanentes do comprador, com IDs `clan:emerald`, `clan:sapphire`, etc. O método `ShopService.hasClanTag(UUID, nome)` permite ao futuro sistema de clans consultar esses desbloqueios. Nenhum clan é criado ou alterado automaticamente, pois esse sistema ainda não está integrado. As cobranças dessas opções exigem também `clan-tags-enabled: true`: ative somente depois de integrar a aplicação da clan tag. Produtos novos são incorporados ao `shop.yml` existente sem substituir as credenciais, preços ou códigos já configurados.

Pedidos e ranks sobrevivem a reinícios. Reembolsos, contestações e revogação automática de benefícios não fazem parte desta etapa e precisam de tratamento administrativo. Não foi efetuado pagamento real. Com `shop-allow-test-delivery: false`, aprovações de sandbox são registradas como `test_approved` e exibidas como `Aprovado (teste)`, sem liberar tags. Para testar também a entrega em novos pedidos, habilite explicitamente `shop-allow-test-delivery: true` somente no servidor de testes.

## Verificação

Os testes verificam requisição Pix e repetição com corpo/chave idênticos, bloqueio de respostas inconsistentes e de pagamentos de teste, e leitura do QR Code renderizado em 128 × 128. O teste HTTP usa servidor local, sem transações no Mercado Pago.

Integração baseada na [documentação oficial de Pix com Orders](https://www.mercadopago.com.br/developers/pt/docs/checkout-api-orders/payment-integration/websites/pix) e no [teste oficial de Pix](https://www.mercadopago.com.br/developers/pt/docs/checkout-api-orders/integration-test/pix).

## Localização nas sources

Pagamentos e entrega ficam em `wild-core/src/main/java/br/com/wildmc/core/shop`. Menus, livros, cupons e mapa Pix ficam em `wild-lobby/src/main/java/br/com/wildmc/lobby/shop`. Veja o [mapa dos pacotes](architecture.md).
