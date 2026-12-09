# Party

O Core registra `/party` e `/pc`. O Proxy Core executa as ações e mantém o
estado único para os jogadores da network. Os dois plugins precisam ser atualizados.

Comandos observados na ajuda da referência:

- `/party <jogador>`: convida, criando uma party privada quando necessário.
- `/party aceitar <jogador>`: aceita um convite válido.
- `/party sair`: sai da party.
- `/party acabar`: encerra a party, apenas pelo líder.
- `/party expulsar <jogador>`: remove um membro, apenas pelo líder.
- `/party membros`: lista membros e líder.
- `/party teleportar`: chama os membros para o servidor do líder.
- `/party entrar <jogador>`: entra numa party pública.
- `/pc <mensagem>`: conversa privada entre os membros.

Complementos implementados para os fluxos de party pública e liderança:
`/party publica`, `/party privada`, `/party promover <jogador>`.
Essas três sintaxes não foram confirmadas na referência.

Nesta implementação, o limite é dez membros, convites duram 60 segundos e
membros desconectados têm 60 segundos para retornar. Ao sair ou expirar a
conexão do líder, a liderança passa ao primeiro membro restante.
Convites anteriores são invalidados ao transferir ou encerrar a party.

O estado é de sessão: reiniciar o proxy encerra parties e convites.
A entrada conjunta em filas e partidas depende de integração futura com as modalidades.
Não foram enviados convites a terceiros no servidor de referência.

Validação: quatro testes automatizados cobrem convite, party privada/pública,
expulsão, permissões de líder e transferência de liderança.
Ainda é necessária validação entre dois clientes conectados ao proxy real.

## Localização nas sources

O serviço do proxy fica em `wild-proxy-core/src/main/java/br/com/wildmc/proxy/party`. A ponte Spigot fica em `wild-core/src/main/java/br/com/wildmc/core/service/party`. Veja o [mapa dos pacotes](architecture.md).
