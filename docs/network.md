# Implantação e atualização

Os diretórios, endereços, portas, mapas e arquivos de execução pertencem à instalação
administrada. O repositório distribui código, modelos públicos e ferramentas;
não publica a topologia de uma instalação particular.

## Papéis dos servidores

| Papel | Plugins |
| --- | --- |
| Proxy BungeeCord | `wild-proxy-core` |
| Login | `wild-core`, `wild-login` |
| Lobby principal | `wild-core`, `wild-lobby` |
| Academy | `wild-core`, `wild-academy` |
| Lobby HG | `wild-core`, `wild-hg` |
| Sala HG | `wild-core`, `wild-hg-room` |
| Lobby Duels | `wild-core`, `wild-duels` |
| Sala Duels | `wild-core`, `wild-duels-room` |

É possível executar múltiplos backends por papel. Configure destinos únicos no
proxy, portas disponíveis e o mesmo banco do Core nos backends Spigot.
Restrinja o acesso aos backends ao proxy e habilite o encaminhamento de UUIDs.

## Manifesto privado

`config/network-servers.example.json` é um exemplo com nomes e portas ilustrativos.
Copie-o para `config/network-servers.local.json` e ajuste os servidores, caminhos
relativos à raiz de execução, portas e plugins. O arquivo `.local.json` é ignorado
pelo Git e excluído do pacote de sources. Use `-ManifestPath` para outro manifesto.
Mundos, credenciais, logs, backups e posições administrativas permanecem fora do Git.

## Compilar e instalar

```powershell
.\gradlew.bat build releaseJars
.\scripts\deploy-plugins.ps1 -NetworkPath <raiz-dos-servidores> -ValidateOnly
.\scripts\deploy-plugins.ps1 -NetworkPath <raiz-dos-servidores> -Plugin wild-duels-room
```

O instalador verifica os caminhos, a existência dos JARs e os hashes SHA-256.
`-WhatIf` mostra as operações. Servidores desligados recebem os arquivos em
`plugins`; portas ocupadas recebem uma atualização em `plugins/update`, aplicada
na próxima inicialização Spigot. Versões anteriores ficam no diretório de backup
definido no manifesto. A verificação por porta pressupõe que o manifesto descreve
processos administrados nessa máquina. No proxy, aplique a atualização pendente
com seu processo de implantação antes de iniciar o Java.

Use o procedimento normal de início e encerramento de sua instalação. Preserve
as pastas de dados ao atualizar e não use `/reload`. Alterar destinos ou plugins
exige reinício dos processos afetados.

Veja [salas HG](hg-rooms.md) e [salas Duels](duels-rooms.md) para os procedimentos
de cadastro dos mapas e preparação das partidas.
