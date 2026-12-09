# Persistência de jogadores

O Core mantém um pool de conexões MariaDB compatível com MySQL. `database.pool-size` define o limite de conexões por backend, com padrão 8 e intervalo aceito de 2 a 32. Cada conexão emprestada deve ser fechada com `try-with-resources`; fechar a conexão a devolve ao pool.

Os dados de `wild_player_data` são carregados no pré-login assíncrono. As consultas ao cache devolvem cópias independentes. Não há carregamento oculto no banco ao abrir um menu: os dados precisam estar carregados antes de usar o serviço.

## Gravações

`PlayerDataService.put` mantém a assinatura anterior, mas passa a enfileirar a gravação. `save` faz a mesma substituição de categoria e devolve um `CompletableFuture<Void>` para quem precisa confirmar o resultado. A alteração fica disponível no cache imediatamente; a conclusão do futuro indica que a transação foi confirmada no banco.

Para modificar apenas um campo, use `set`. Para uma operação dependente do valor atual, use `update`. A atualização é aplicada à cópia local e novamente ao documento mais recente, dentro de uma transação com bloqueio da linha. A função deve modificar somente o documento recebido, sem efeitos externos ou chamadas ao Bukkit. Opções do Damage e seus recordes usam essas operações para não sobrescrever alterações independentes.

A fila tem um executor próprio e aceita até 4096 tarefas pendentes. As gravações são ordenadas dentro de cada backend. Uma falha é registrada no log e a sessão afetada é encerrada para não continuar utilizando dados apresentados como salvos. O cache é recarregado na próxima conexão. Não há promessa de recuperação automática de gravações que falharam: o futuro termina com erro, e o log identifica o jogador afetado.

Perfis, tags, cores Savage, skins e layouts de kits deixam de espelhar cada alteração em arquivos locais. Os arquivos antigos continuam sendo aceitos para migração; os registros existentes no MySQL têm precedência. As configurações administrativas de arenas e NPCs continuam em YAML.

## Transferências

O proxy solicita uma confirmação pelo canal `wild:data` antes de uma troca entre backends. O servidor de origem fecha o menu aberto, suspende novas interações durante a transferência e aguarda os serviços registrados concluírem suas gravações. No Academy, isso também encerra o treino de Damage, restaura o inventário e aguarda a fila de estatísticas e XP.

Somente a confirmação da conexão atual, com o identificador esperado, libera a troca. Em caso de erro ou ausência de confirmação por 10 segundos, o proxy cancela a tentativa. A primeira conexão, que ainda não possui servidor de origem, segue o fluxo de autenticação normal.

O protocolo não faz replicação contínua entre caches de jogadores online em servidores diferentes. Substituir uma categoria inteira com `put` ou `save` também não combina alterações concorrentes: para isso, use `set` ou `update`.

## Encerramento e atualização

No encerramento normal, o Core aguarda a fila por até 20 segundos antes de fechar o pool. Se o prazo for ultrapassado, registra um erro explícito. Uma interrupção forçada do processo pode perder alterações ainda não confirmadas; a fila fica em memória.

Atualize o proxy, o Core em todos os backends e os plugins Lobby e Academy juntos, com a network desligada. Preserve as pastas de dados e as credenciais existentes. Não use `/reload`.

## Localização nas sources

Os serviços estão em `wild-core/src/main/java/br/com/wildmc/core/service/data` e os repositórios em `core/database`. A confirmação no proxy fica em `wild-proxy-core/src/main/java/br/com/wildmc/proxy/network`. Veja o [mapa dos pacotes](architecture.md).
