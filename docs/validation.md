# Validação da network

## Versão atual

A atualização de 8 de dezembro de 2026 inclui 102 testes automatizados. A preparação do commit usa uma compilação limpa dos seis plugins, sem o módulo local incompleto de outro projeto.

As integrações do HG verificaram cinco destinos, scoreboard, rankings Top 100, dez páginas, cliques, seletor HG/Scrim e o pódio de XP com skins e persistência. O menu Walls foi conferido em Spigot 1.8.8. O instalador de plugins foi exercitado em pastas isoladas para validar os caminhos, backups, cópias pendentes e hashes. Os detalhes e limites estão em [HG](hg.md), [menus](menus.md) e [pastas da Network](network.md).

## Validação inicial da base

Validação realizada em 8 de dezembro de 2026, após as quatro etapas de revisão da base.

## Ambiente

- Spigot 1.8.8 (`v1_8_R3`) executado com Java 8.
- BungeeCord da mesma distribuição usada pela network, executado com Java 21.
- Um proxy, Login, dois lobbys e Academy Lobby, todos ligados simultaneamente.
- Banco MariaDB separado, compatível com o acesso MySQL utilizado pelo projeto.
- Conexões Minecraft pelo protocolo 47, passando pelo proxy e pelo encaminhamento de UUID.

Os processos ficaram restritos a `127.0.0.1`, com portas e banco distintos dos servidores reais. As contas, pedidos e respostas de pagamentos utilizados eram de teste. Nenhuma credencial de pagamento real foi necessária.

## Testes automatizados

A compilação e os 90 testes automatizados passaram com:

```powershell
.\gradlew.bat build releaseJars
```

A suíte cobre persistência e transações, estado das skins, equipes da TAB, geometria e pacotes de hologramas, paginação, configurações dos menus, regiões e opções do Damage, senhas, autorização do Login, party, confirmação de transferências e validação dos pagamentos.

Nesta etapa foram acrescentados casos para autenticação somente pelo backend atual do Login, descarte da sessão ao desconectar, rejeição de outra identidade, mensagens atrasadas após o prazo da transferência e necessidade de habilitação explícita para entregar pagamentos de teste.

## Integração executada

| Fluxo | Resultado observado |
| --- | --- |
| Conta offline nova | Passou pelo Login, registrou a senha e foi encaminhada ao lobby. |
| Conta já registrada | Exigiu login novamente após desconectar; senha incorreta não liberou o acesso. |
| Acesso antes da autenticação | Comandos de party e transferência não ultrapassaram o Login. Mensagem `wild:auth` enviada pelo próprio cliente não autenticou a conta. |
| Identidade | O UUID permaneceu igual entre Login, Lobby, Lobby 2 e Academy. |
| Gravação seguida imediatamente de transferência | Cinco trocas consecutivas receberam os dados mais recentes no destino. |
| Preferências | Alterações feitas no menu permaneceram após mudar de backend e reconectar. |
| Skin inicial e customizada | A skin inicial permaneceu entre servidores; a seleção feita no menu foi mantida nas trocas e na reconexão. |
| Party | Convite, aceite, listagem e chat funcionaram entre jogadores em servidores distintos. A chamada do líder transferiu o membro pelo fluxo de confirmação de gravação. |
| Pagamento divergente | Um valor diferente do pedido não entregou a tag. |
| Aprovação simulada | Executou a rotina de confirmação e concedeu a tag por 90 dias, com recibo e possibilidade de seleção pelo `/tag`. |
| Repetição de aprovação | O mesmo pedido não prorrogou novamente a tag nem gerou outro recibo. |
| Compra e troca de servidor | O direito à tag e a seleção apareceram no backend de destino. |
| Falha na preparação da transferência | A tentativa foi cancelada e o jogador continuou podendo interagir no servidor de origem. |
| Preparação além do prazo | A tentativa foi cancelada após o prazo; a confirmação atrasada não iniciou uma transferência antiga. Uma nova tentativa funcionou. |
| Lobby desligado | A entrada escolheu o outro lobby disponível. A tentativa de ir ao desligado mostrou `O servidor lobby está desligado.` e manteve o jogador no servidor atual. |
| Reinicialização completa | Após encerrar e iniciar banco, proxy e os quatro backends, conta, dados, skin, preferências e tag comprada permaneceram corretos. |
| Repetição do pedido após reiniciar | A aprovação já processada continuou sem duplicar a entrega. |

O fluxo principal também foi repetido com outras contas de teste, do registro à compra simulada e reconexão. As correções encontradas na integração foram verificadas novamente no mesmo ambiente.

## Correções encontradas na integração

A saída do Damage durante a preparação de uma transferência restaurava o inventário, mas mantinha a posição dentro da arena. Sem um spawn configurado que substituísse essa posição, retornar ao Academy iniciava outro treino imediatamente. A preparação agora leva o jogador à saída configurada antes de confirmar a transferência. O teste real confirmou uma única morte contabilizada, a gravação de XP e o retorno ao inventário de lobby, inclusive ao trocar de servidor durante um treino ativo.

No BungeeCord utilizado pela network, uma consulta `PlayerCount` a um servidor não cadastrado responde somente com o nome do subcanal, sem servidor e quantidade. Os menus tratavam esse retorno como pacote truncado e repetiam avisos no console. A leitura foi centralizada em `PlayerCountReply`: esse retorno é ignorado, respostas completas continuam atualizando os contadores e pacotes realmente truncados ou inválidos continuam sendo rejeitados. A repetição das consultas na network de teste não gerou os avisos anteriores.

## Alcance da validação

Para nomes premium, foi observado o pedido de autenticação criptográfica do proxy, e a liberação de conexões reconhecidas como originais é coberta por testes automatizados. O login completo com uma conta Microsoft real não foi executado nesta validação.

Os pagamentos foram simulados na rotina de confirmação do Core, usando o banco isolado e entrega de teste habilitada apenas nesse ambiente. Os clientes HTTP de pagamento têm testes automatizados, mas esta etapa não gerou nem pagou um Pix real no Mercado Pago.

A execução foi funcional, com poucas contas simultâneas. Não constitui um teste de carga, de longa duração ou de todas as combinações de clientes e mods. A aprovação dos testes também não implementa modalidades e opções de interface que ainda estejam documentadas como pendentes.

## Operação

O conjunto implantado deve manter o Core atualizado em todos os backends, junto dos plugins de cada servidor e do proxy. Os arquivos de configuração, mapas, IDs e posições existentes devem ser preservados. Inicie os backends antes de liberar o acesso pelo proxy e faça atualizações com encerramento normal, sem `/reload`.

Os detalhes dos serviços estão em [Persistência](persistence.md), [Skins](skins.md), [Entidades](entities.md) e [Menus](menus.md).

## Reorganização dos pacotes

Após a validação inicial de 90 testes, a suíte passou a ter 100 testes com as verificações do grupo HG, da scoreboard e dos rankings. A organização atual separa os sistemas em pacotes e mantém os testes nos mesmos pacotes das classes testadas. A compilação limpa verifica que nenhuma classe do caminho antigo é necessária. O mapa está em [Organização do código](architecture.md).

Os testes de integração do HG e os limites do ranking de clans estão descritos em [HG](hg.md). As validações históricas acima não representam partidas HG completas nem cobranças reais.

A compilação limpa da reorganização executou os 100 testes sem falhas. Os JARs foram inspecionados para confirmar os 52 caminhos novos e a ausência das classes nos caminhos antigos. Uma inicialização isolada de Core e HG confirmou o carregamento, a recuperação dos cinco hologramas e do modo Scrim salvo, além da abertura de perfil, preferências, estatísticas e skins.

## Lobby do Duels

A etapa do Duels elevou a suíte a 111 testes, incluindo a formatação dos dados e o roteamento do novo grupo. A compilação dos sete plugins e a validação isolada do lobby passaram. Os resultados e limites estão em [Duels](duels.md). A instalação do proxy permanece pendente do próximo reinício quando ele está ligado.

A validação dos nove NPCs do Duels conferiu as propriedades assinadas enviadas ao cliente, cliques esquerdo, direito e interact-at, listagem, remoção, alias e IDs distintos. As nove assinaturas foram verificadas com a chave pública de sessão. Clicar nos NPCs não altera o histórico da scoreboard. Não foi validada uma partida completa: os NPCs ainda não iniciam modalidades.


## Menus de Duels e organização do inventário

A validação isolada em Spigot 1.8.8 conferiu os nove menus: materiais, quantidades, opções de equipe e papel de mapas. Nos seis editores, foram testadas troca de posições, gravação pelo Core, reabertura do formato salvo, redefinição e retorno ao menu de origem. Essas ações não registram partidas no histórico da scoreboard. Fast Trap e UHC usam kits iniciais ainda não comparados com a referência; partidas e mapas selecionáveis continuam pendentes.

A reorganização da hotbar foi conferida com cliques, Shift, teclas numéricas e arraste, incluindo os cinco itens específicos do Academy. Os testes também verificaram bloqueio de descarte e transferência para menus, corante no cursor sem duplicação e cooldown de três segundos da visibilidade. Esses testes de integração são separados dos 111 testes automatizados do projeto.
