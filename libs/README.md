# Dependências locais

As bibliotecas ficam fora da publicação. Disponibilize localmente:

- `spigot-1.8.8.jar`: servidor Spigot 1.8.8 com CraftBukkit, NMS e Authlib, gerado com BuildTools.
- `BungeeCord.jar`: servidor BungeeCord compatível com a API usada pelo projeto.
- `proxy/*.jar`: bibliotecas da mesma distribuição BungeeCord, incluindo API, eventos, configuração, chat, protocolo, Netty e Guava.

O caminho do proxy pode ser alterado com `-PproxyJar=<caminho>`. Mantenha servidor e bibliotecas da mesma versão. As demais dependências são resolvidas pelo Gradle.
