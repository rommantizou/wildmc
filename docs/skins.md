# Skins e sessão do jogador

O `SkinService` do Core é responsável por capturar a textura original do perfil recebido no login, aplicar a textura selecionada e coordenar a persistência. A biblioteca em `shared-ui` mantém o catálogo e apresenta os menus; ela não reaplica skins no evento de login nem guarda uma segunda cópia da skin original.

O estado salvo na categoria `skin` de `wild_player_data` diferencia:

- `initial.value` e `initial.signature`: a textura aleatória atribuída à conta offline.
- `custom.value` e `custom.signature`: a textura escolhida na biblioteca.
- `state-version`: a versão do formato, atualmente 1.

Os campos anteriores `value`, `signature` e `initial-assigned` são mantidos para compatibilidade de leitura. Ao carregar um registro antigo, o Core reconhece a textura inicial quando ela está sinalizada e corresponde ao catálogo inicial. Uma textura diferente é preservada como personalizada. Se o formato antigo já perdeu a textura inicial de uma conta offline, o Core pode atribuir uma nova base ao migrar um registro que possua `initial-assigned`.

O botão de restaurar aparece somente quando existe uma escolha personalizada. Restaurar remove essa escolha e aplica a textura inicial da conta offline ou a textura original capturada para a conta premium. A textura original premium não é gravada como substituta permanente: se o jogador alterar a skin da conta fora da network, o próximo login pode receber a nova textura original.

`select` e `restore` devem ser chamados na thread do servidor e devolvem um `CompletableFuture<Void>`. O futuro só termina com sucesso depois de o banco confirmar a gravação e o perfil da sessão atual ser atualizado. Uma segunda alteração é recusada enquanto a anterior estiver pendente. Desconectar cancela a aplicação visual daquela sessão; uma gravação já aceita ainda pode concluir, e será lida normalmente no próximo login.

A atualização visual durante o jogo continua na biblioteca de interface compatível com 1.8. O Core aplica o perfil e a biblioteca atualiza a exibição após a confirmação, preservando a rotina existente de atualização do cliente.

As sessões de skins, escolhas de tags, dados locais de perfil e times controlados pelo Core são limpos quando o jogador sai. O catálogo compartilhado de texturas e cabeças permanece em cache, pois não contém estado de sessões individuais.

## Localização nas sources

O serviço permanece em `wild-core/src/main/java/br/com/wildmc/core/service/skin`. Os menus e a biblioteca visual ficam em `shared-ui/src/main/java/br/com/wildmc/shared/ui/profile`. Veja o [mapa dos pacotes](architecture.md).
