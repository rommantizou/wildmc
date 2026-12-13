# Gerador de mapas HG

O `wild-map-generator` executa em um servidor separado e sem Core, banco ou conexão ao proxy. Usa TerrainControl **2.7.2 para Spigot 1.8.8**. O JAR antigo do pacote Harvy é de 1.7 e não deve ser instalado na nossa rede.

Download oficial: https://github.com/MCTCP/TerrainControl/releases/download/v2.7.2/TerrainControl-Bukkit.jar

O preset padrão `harvy-v2` mantém o relevo moderado, cavernas e ravinas e usa os 21 modelos BO2/BO3 fornecidos no pacote Harvy. Os modelos são distribuídos por bioma: selva, pântano, pinheiros, árvores de savana e árvores coloridas de floresta. O formato e os blocos dos modelos foram preservados, corrigindo o material inválido `_WOOL:10` para `WOOL:10` e habilitando sua utilização como árvores. Não gera dungeons de baús/spawners. Alterar somente a seed mantém o estilo e muda a distribuição do terreno, árvores e recursos.

## Instalar

Compile `gradlew :wild-map-generator:jar` com Java 17 e copie `wild-map-generator/build/libs/wild-map-generator.jar` para `build/release/plugins/`. O servidor gerador executa com **Java 8**.

Execute `scripts/setup-map-generator.ps1 -ServerJar <server.jar 1.8.8> -TerrainControlJar <TerrainControl-Bukkit.jar> -Destination <pasta nova> -MapsDirectory <pasta maps da sala HG>`.

A pasta preparada possui `iniciar.bat`. Os três jobs iniciais têm IDs `harvy-tree-01`, `harvy-tree-02` e `harvy-tree-03`, seeds diferentes e raio jogável de 512 blocos. O processo desliga após concluir os jobs. A porta é 25596, somente localhost. Não execute dois geradores nessa mesma porta.

## Novos mapas

Edite `plugins/wild-map-generator/config.yml`: adicione `id:seed` em `jobs` e execute `iniciar.bat`. IDs têm até 16 caracteres minúsculos, números, `_` e `-`. Mapas concluídos com a mesma seed, raio e identificação de preset são pulados; um destino existente com outros dados é recusado, sem sobrescrever. Use um ID novo para testar um preset diferente. Uma interrupção deixa o mundo de trabalho preservado: configure `resume: true` para continuar aquele job. A retomada exige a mesma seed e arquivos de preset; se algum deles mudou, use outro ID.

Para operar pelo console, configure `auto-start: false` e `shutdown-when-finished: false`, então use:

- `hgmap generate <id> <seed> [raio]`
- `hgmap status`

No jogo, esses comandos exigem OP/permissão `wild.maps.admin`. A geração é feita no thread principal com cota de chunks por tick. Uma segunda passagem garante a decoração de todos os chunks internos. A exportação ocorre em segundo plano após salvar, descarregar o mundo e aguardar a fila de gravação de regiões do Spigot. Cada mapa pronto tem `wild-map.properties`. A exportação só publica a pasta final após concluir a cópia. A integração de população/gravação usa a API interna `v1_8_R3` e exige Spigot 1.8.8.

## Usar nas partidas

Os mapas são exportados diretamente para `plugins/wild-hg-room/maps/<id>`. Com a sala HG desligada, adicione os IDs em `maps.list` no seu `config.yml`, mantenha `terrain.radius: 512` e configure `maps.current: 0` para começar pelo primeiro. Ligue a sala. O sistema existente copia o original, monta nosso coliseu e avança a rotação após cada partida. O gerador não cria um segundo coliseu e não modifica mapas existentes.

A área pré-gerada inclui uma margem de aproximadamente 256 blocos além da borda jogável. Mantenha a distância de visão do backend HG em até 12 chunks e não amplie a borda além do raio exportado: a sala recebe um mapa pronto e não precisa executar TerrainControl. Para aumentar o raio, gere um novo mapa completo.

O preset com árvores do Harvy fica em `plugins/wild-map-generator/presets/harvy-v2`. A opção `preset: harvy-v2` o seleciona. O preset anterior, com árvores vanilla, continua disponível com `preset: wild-natural-v1` em `plugins/wild-map-generator/preset`. Use IDs novos ao trocar o preset. Mudanças neles valem somente para novas gerações. O mapa Harvy original e os mapas vanilla continuam disponíveis na biblioteca.

A distribuição usa jungle menor e rara (BiomeSize: 2, BiomeRarity: 12) e prioriza áreas abertas de planície (BiomeRarity: 100). As árvores personalizadas têm uma tentativa por chunk, com chances reduzidas e sem opção final garantida. Esses ajustes só afetam novas gerações; mapas já exportados permanecem como estão.

O preset HG não usa preenchimento automático de mar e mantém rios desativados. A água vem de laguinhos pequenos e raros e de poucas nascentes subterrâneas. Lagos de lava ficam restritos ao deserto; nos demais biomas há apenas nascentes de lava em pedra entre as alturas 8 e 24. As ravinas têm raridade 1, comprimento de 30 a 60 e profundidade 2. As árvores mantêm distribuição aleatória, com tolerância limitada de sobreposição: BO2 sem escavação e colisão máxima de 12%; BO3 com no máximo 15% fora do ar. Não há espaçamento rígido em grade.
