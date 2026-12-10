# Clans da network

O sistema fica no `wild-core` e compartilha clans, cargos, convites e chat entre todos os backends pelo banco de dados. Os comandos seguem a ajuda observada no servidor de referência. A criação na nossa network é exclusiva para VIPs e equipe, conforme definido pelo operador.

## Comandos

| Comando | Ação |
| --- | --- |
| `/clan` | Mostra a ajuda. |
| `/clan ver [nome ou tag]` | Mostra nome, tag, líder, data de criação e membros. Sem alvo, consulta seu clan. |
| `/clan membros [nome ou tag]` | Lista os membros e seus cargos. |
| `/clan criar <nome> <tag>` | Cria o clan e torna o criador líder. |
| `/clan convidar <jogador>` | Convida um jogador já conhecido na network, mesmo em outro servidor ou offline. |
| `/clan convites` | Lista convites ativos. |
| `/clan aceitar <nome ou tag>` | Aceita um convite. |
| `/clan negar <nome ou tag>` | Recusa um convite. |
| `/clan sair` | Sai do clan; o líder precisa transferir a liderança ou apagar o clan. |
| `/clan promover <jogador>` | Promove um membro a administrador. |
| `/clan rebaixar <jogador>` | Rebaixa um administrador a membro. |
| `/clan expulsar <jogador>` | Remove um membro do clan. |
| `/clan transferir <jogador>` | Solicita transferência de liderança. Confirme com o mesmo comando seguido de `confirmar`. |
| `/clan apagar` | Solicita exclusão do clan. Confirme com `/clan apagar confirmar`. |
| `/clan chat` | Alterna entre chat público e chat do clan. |
| `/clan chat <mensagem>` ou `/cc <mensagem>` | Envia uma mensagem ao clan sem mudar o modo de chat. |

Os aliases `/cla` e `/clans` são aceitos. Subcomandos também aceitam `info`, `view`, `members`, `create`, `delete`, `disband`, `leave`, `invite`, `transfer`, `promote`, `demote`, `kick`, `invites`, `accept` e `deny`.

## Permissões e limites

- **Líder:** convida, promove, rebaixa, expulsa, transfere a liderança e apaga o clan.
- **Administrador:** convida e expulsa membros comuns. Não pode expulsar outro administrador ou o líder, nem alterar cargos.
- **Membro:** consulta informações, conversa e pode sair.

Cada UUID pertence a no máximo um clan. Nome e tag são únicos sem distinguir maiúsculas de minúsculas. O nome aceita 3–24 letras, números ou `_`; a tag aceita 2–5 letras ou números e é exibida em maiúsculas. Consultas dão prioridade à tag quando ela coincidir com o nome de outro clan.

Transferência e exclusão exigem confirmação em 30 segundos, vinculada ao clan atual e ao destinatário da transferência. Toda alteração verifica o cargo novamente no banco dentro da transação. Leituras antigas de outro servidor não concedem permissões.

Configuração no `config.yml` do Core:

```yaml
clans:
  max-members: 20
  invite-seconds: 600
  creation-ranks: [vip, native, wild, savage]
  staff-ranks: [admin, mod+, mod, trial, builder]
```

`wild.clan.create` também permite criar e tem padrão OP. Os ranks de criação são reconhecidos tanto pelas permissões `wild.tag.<rank>` quanto pelas compras ativas na loja. Os cargos da equipe são reconhecidos pelas respectivas permissões de tag. Jogadores sem esses acessos podem aceitar convites e participar normalmente. Não há cobrança para criar clans.

O limite de membros aceita valores de 2 a 100. O limite é conferido no aceite, sob bloqueio do clan, para impedir lotação excessiva em aceitações simultâneas. Convites expiram, convites duplicados ativos são recusados e entrar em um clan remove os demais convites recebidos.

## Perfil, tag e ranking

O perfil mostra o nome real do clan; seu botão de clan consulta as informações atuais. A tag aparece ao lado do nick na lista e nas equipes da scoreboard, inteiramente em cinza (`&7[TAG]`), incluindo os colchetes. Ela não é acrescentada ao nome do jogador nas mensagens do chat. A preferência `prefs.clan-tag`, já presente no perfil, controla essa exibição. O sistema usa `PlayerSuffixService` sem substituir as tags de rank.

No HG e Scrim, a leaderboard lista os clans cadastrados como `CLAN - 0`, mesmo sem perfil ou XP dos membros. O XP de clan será implementado posteriormente; não há soma do XP individual. A lista de clans é consultada em segundo plano a cada dois segundos, incluindo criações e exclusões, sem recarregar os rankings individuais nesse intervalo. Enquanto todos têm zero, a ordenação é alfabética, mantendo o limite existente de 100 entradas. A tabela antiga `wild_hg_clan_ranking` não é apagada, mas deixa de alimentar a consulta.

## Persistência e sincronização

As tabelas `wild_clans`, `wild_clan_members` e `wild_clan_invites` armazenam o estado compartilhado. A associação é por UUID, com atualização do nome do membro ao conectar. Criação, aceite e administração são transacionais. Excluir o clan remove seus membros e convites por chaves estrangeiras.

Notificações e mensagens privadas usam `wild_clan_events`, consultada em segundo plano a cada segundo. A entrega considera o UUID destinatário ou a associação atual ao clan, sem publicar mensagens no chat público. `wild_clan_event_lock` ordena a gravação dos eventos para impedir que uma leitura pule mensagens de outra transação ainda não confirmada. Eventos com mais de 24 horas e convites expirados são limpos periodicamente. O chat limita mensagens a 200 caracteres e aplica intervalo mínimo de 750 ms.

O estado de chat particular é local à conexão e é removido ao sair. O vínculo ao clan persiste ao trocar de servidor e ao reiniciar. O banco não é consultado no thread principal para executar comandos ou entregar mensagens; apenas a criação inicial do esquema ocorre na ativação do plugin.

## Instalação e validação

Atualize o Core em todos os backends. Os módulos que incorporam `shared-ui` também precisam dos JARs atualizados para exibir o clan no perfil e no ranking. Reinicie os servidores que estiverem usando os JARs anteriores.

Os testes automatizados cobrem validação de nomes, duplicidade, persistência, convites, expiração, limites, cargos, transferência, exclusão, autorização após rebaixamento e chat. Um teste concorrente usa dois repositórios para verificar o limite de membros. O teste do ranking confere inclusão de clans novos sem perfil, pontuação zero independentemente do XP individual e remoção após exclusão.

A verificação isolada em dois Spigots 1.8.8 com MariaDB usa três jogadores de teste para conferir criação por VIP, bloqueio de Membro, convites e chat entre servidores, tag no nick, transferência, exclusão e persistência após reconectar em outro backend. O jogador fora do clan não recebe as mensagens privadas. O servidor público de referência foi consultado apenas para leitura da ajuda e mensagens; nenhum clan foi criado ou alterado nele.
