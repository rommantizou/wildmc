# Pastas dos servidores

Os servidores de execução ficam em `Network`, ao lado de `Sources`:

```text
wildmc/
├── Sources/
└── Network/
    ├── Proxy/
    ├── Login/
    ├── Lobbies/
    │   ├── Lobby-1/
    │   ├── Lobby-2/
    │   ├── Lobby-3/
    │   ├── Lobby-4/
    │   └── Lobby-5/
    ├── Academy/
    │   └── Academy-lobby/
    ├── HG/
    │   ├── HG-1/
    │   ├── HG-2/
    │   ├── HG-3/
    │   ├── HG-4/
    │   └── HG-5/
    ├── Duels/
    │   ├── Duels-1/
    │   ├── Duels-2/
    │   ├── Duels-3/
    │   ├── Duels-4/
    │   └── Duels-5/
    └── Backups/
        └── Plugins/
```

Cada servidor mantém seu mundo, configurações, plugins e `iniciar.bat`. Os scripts usam `cd /d "%~dp0"`, portanto executam no diretório em que estão, mesmo após mover o grupo.

Os diretórios foram separados dos nomes dos destinos no proxy. `Lobbies/Lobby-1` continua sendo o destino `lobby`, e `HG/HG-1` continua sendo `hg`. Portas, IDs e configurações dos plugins não mudam com essa organização. Não crie uma segunda pasta `HG/HG` ou `Lobbies/Lobby` para esses destinos.

O mapa dos 18 servidores, suas portas e plugins está em [`config/network-servers.json`](../config/network-servers.json). Os mundos, configurações privadas e backups de execução continuam fora do Git.

## Inicialização

Abra o `iniciar.bat` dentro da pasta do servidor desejado. Proxy e Login permanecem na raiz da Network; os lobbys principais ficam em `Lobbies`, e os lobbys de modalidade ficam em seu grupo. Encerre servidores com `stop` antes de mover suas pastas ou mundos.

## Instalação dos plugins

No PowerShell do Windows, a partir de `Sources`, confira os caminhos antes de instalar:

```powershell
.\scripts\deploy-plugins.ps1 -ValidateOnly
```

Depois de gerar os JARs em `build/release/plugins`, instale apenas o plugin desejado:

```powershell
.\scripts\deploy-plugins.ps1 -Plugin wild-hg
```

Sem `-Plugin`, o script seleciona todos os plugins do mapa. Para outra pasta de execução, use `-NetworkPath 'D:\Minecraft\Network'`. `-WhatIf` mostra as operações sem modificar arquivos.

O script verifica todos os caminhos antes de copiar. Em servidores desligados, instala em `plugins`; quando a porta do servidor está em uso, prepara o JAR em `plugins/update` para o próximo reinício. O `iniciar.bat` do proxy aplica sua atualização pendente antes de iniciar o Java. No Spigot, a pasta de atualização é processada durante a inicialização.

As versões anteriores são guardadas em `Backups/Plugins/deploy-<data>/<destino>`. As cópias são verificadas por SHA-256. Ao atualizar um servidor desligado que ainda tenha um JAR pendente, o script atualiza também essa cópia para não restaurar uma versão antiga no próximo início. Use o script em uma instalação local na qual as portas do mapa correspondam aos servidores administrados.
