# Operadores da network

O Core sincroniza o status de operador dos backends Spigot pelo MySQL. O registro é identificado por UUID, na tabela `wild_network_operators`. Cada backend precisa do Core atualizado, do mesmo banco e do encaminhamento de UUIDs pelo proxy.

`/op <jogador>` concede OP global e `/deop <jogador>` o remove. Os comandos podem ser executados por um operador autorizado ou pelo console, incluindo os nomes `minecraft:op` e `minecraft:deop`. A permissão continua sendo `minecraft.command.op` ou `minecraft.command.deop`. O banco é atualizado antes de aplicar a mudança local. Os demais servidores atualizam os estados a cada dois segundos; ao conectar, a conta carrega seu estado diretamente do banco antes dos eventos de entrada.

O jogador de destino deve estar online ou já ter entrado na network com a versão atual do Core, para que seu UUID seja conhecido. O Core registra os nomes/UUIDs em `wild_players`; isso permite conceder OP a uma conta conectada em outro backend ou offline. Mudanças de nome não transferem o OP para outro UUID.

## Migração

Na primeira inicialização de cada backend, os operadores existentes em `ops.json` são importados somente se seu UUID ainda não tiver registro no banco. Uma revogação é gravada como `enabled=false` e permanece como referência: importar um arquivo local antigo não restaura esse OP.

Depois da migração, o banco é a referência. Não edite `ops.json` para administrar o status global. Um plugin que precisa alterar OP pode obter `OperatorService` no registro de serviços do Core e chamar `set(uuid, name, enabled)`; essa gravação é assíncrona e será propagada. Chamadas diretas de outros plugins a `Player.setOp` não são gravadas como alterações globais e podem ser substituídas pelo próximo sincronismo.

## Falhas e validação

Se a gravação falha, o comando informa o erro e não aplica uma concessão local. Se não for possível carregar as permissões no login, a entrada é recusada. Uma falha de consulta durante uma sessão preserva o último estado aplicado e gera aviso no console; a atualização será tentada novamente.

Testes de banco cobrem importação, revogação persistente, identidade por UUID e consultas de nome sem diferenciar maiúsculas. A validação com dois servidores Spigot 1.8.8 e MySQL isolado conferiu importação de OP existente, concessão e revogação entre backends, reconexão, troca de servidor, comando pelo console e recusa de autoelevação por jogador sem permissão.

O sistema trata OP do Minecraft nos backends. Os comandos e permissões administrativos do BungeeCord continuam sendo administrados pelo próprio proxy.
