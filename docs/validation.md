# Validação

## Versão de 10 de dezembro de 2026

A validação para publicação passou com **194 testes automatizados, sem falhas**,
executando `gradlew build releaseJars sourceRelease`. Foram gerados os nove JARs
instaláveis e o pacote de sources, sem o manifesto privado de implantação.
O build usa JDK 17 para o Gradle, toolchain Java 8 para os módulos Spigot e a
toolchain declarada no módulo do proxy. A distribuição do Spigot necessária
para compilar deve ser fornecida conforme `libs/README.md`.

A suíte cobre dados e transações, autenticação, permissões globais, clans, XP,
tags e skins, menus, entidades visuais, rankings, pagamentos simulados, salas
HG e o motor de salas Duels. No Duels, inclui persistência dos modelos,
expansão de seleção do Simulator, prioridade de pareamento em arenas prontas,
kits por modalidade, títulos e separação de estatísticas e rankings.

Os testes de Digger e Fast Trap verificam configuração de modalidade, kit do
editor, títulos das scoreboards/leaderboards e isolamento das estatísticas.
Testes de arquivos HG verificam cópias e restauração sem importar dados pessoais.

## Limites

O build e os testes automatizados não substituem a validação de uma partida
completa no cliente Minecraft. Conferências anteriores em ambientes isolados
abrangeram autenticação pelo proxy, menus, hologramas, skins e persistência.
Não constituem homologação de infraestrutura ou pagamentos em produção.
As novas modalidades, pré-carregamento e leaderboards da espera precisam de
verificação visual na instalação que receber os JARs.

O manifesto real de implantação, mundos, endereços, portas, credenciais,
backups e relatórios operacionais particulares ficam fora do repositório.
