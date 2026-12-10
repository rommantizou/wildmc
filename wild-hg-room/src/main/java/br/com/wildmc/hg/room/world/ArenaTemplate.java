package br.com.wildmc.hg.room.world;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.UUID;
import java.util.concurrent.*;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class ArenaTemplate implements AutoCloseable {
  private final Path world, template, backup, storage;
  private final String name;
  private Path preparedSource;

  public ArenaTemplate(JavaPlugin plugin, String worldName, Path source) throws IOException {
    this(plugin, worldName);
    usePreparedSource(source);
  }

  void usePreparedSource(Path source) throws IOException {
    Path canonical = source.toFile().getCanonicalFile().toPath();
    if (Files.isSymbolicLink(source) || canonical.startsWith(world) || world.startsWith(canonical))
      throw new IOException("Mapa original deve estar separado do mundo em uso");
    if (!Files.isRegularFile(canonical.resolve("level.dat"))
        || !Files.isDirectory(canonical.resolve("region")))
      throw new IOException("Mapa pronto inválido: faltam level.dat ou region em " + canonical);
    preparedSource = canonical;
  }
  private final ExecutorService worker =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread thread = new Thread(r, "wild-hg-arena-reset");
            thread.setDaemon(true);
            return thread;
          });

  public ArenaTemplate(JavaPlugin plugin) throws IOException {
    this(plugin, plugin.getConfig().getString("terrain.world", "hg-arena"));
  }

  public ArenaTemplate(JavaPlugin plugin, String worldName) throws IOException {
    this(Bukkit.getWorldContainer().getCanonicalFile().toPath(),
        plugin.getDataFolder().getCanonicalFile().toPath(), worldName);
    if (Bukkit.getWorlds().stream()
        .anyMatch(w -> w.getWorldFolder().toPath().toAbsolutePath().normalize().equals(world)))
      throw new IOException("O mundo da partida deve estar descarregado");
  }

  ArenaTemplate(Path rootDirectory, Path pluginDirectory, String worldName) throws IOException {
    name = worldName;
    if (!name.matches("[a-zA-Z0-9_-]{1,32}")) throw new IOException("Nome do mundo inválido");
    Path root = rootDirectory.toAbsolutePath().normalize();
    world = root.resolve(name).normalize();
    storage = pluginDirectory.toAbsolutePath().normalize();
    template = storage.resolve("arena-templates").resolve(name);
    backup = storage.resolve("previous-arena-" + name);
    if (storage.startsWith(world)
        || world.startsWith(storage)
        || !world.getParent().equals(root)
        || Files.isSymbolicLink(world))
      throw new IOException("O mundo da partida deve ser separado do mundo principal");
  }

  public boolean exists() throws IOException {
    if (preparedSource != null)
      return Files.isRegularFile(preparedSource.resolve("level.dat"))
          && Files.isDirectory(preparedSource.resolve("region"));
    if (!Files.exists(template)) return false;
    if (!Files.isRegularFile(template.resolve(".wild-world"))
        || !new String(Files.readAllBytes(template.resolve(".wild-world")), StandardCharsets.UTF_8)
            .equals(name))
      throw new IOException("Template pertence a outro mundo ou está incompleto");
    return true;
  }

  public CompletableFuture<Void> capture() {
    if (preparedSource != null)
      throw new IllegalStateException("Não é permitido sobrescrever o mapa pronto original");
    return submit(
        () -> {
          if (exists()) return;
          Path staging = storage.resolve("arena-template.tmp-" + UUID.randomUUID());
          try {
            copy(world, staging);
            Files.write(staging.resolve(".wild-world"), name.getBytes(StandardCharsets.UTF_8));
            Files.createDirectories(template.getParent());
            Files.move(staging, template);
          } finally {
            erase(staging);
          }
        });
  }

  public CompletableFuture<Void> restore() {
    return submit(
        () -> {
          if (!exists()) throw new IOException("Template original indisponível");
          Path staging = world.resolveSibling(name + ".reset-" + UUID.randomUUID());
          try {
            copy(preparedSource == null ? template : preparedSource, staging);
            Files.deleteIfExists(staging.resolve(".wild-world"));
            erase(backup);
            if (Files.exists(world)) Files.move(world, backup);
            try {
              Files.move(staging, world);
            } catch (IOException error) {
              if (!Files.exists(world) && Files.exists(backup)) Files.move(backup, world);
              throw error;
            }
          } finally {
            erase(staging);
          }
        });
  }

  private interface IoAction {
    void run() throws IOException;
  }

  private CompletableFuture<Void> submit(IoAction action) {
    return CompletableFuture.runAsync(
        () -> {
          try {
            action.run();
          } catch (IOException error) {
            throw new CompletionException(error);
          }
        },
        worker);
  }

  private void copy(Path source, Path destination) throws IOException {
    Files.walkFileTree(
        source,
        new SimpleFileVisitor<Path>() {
          @Override
          public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
              throws IOException {
            if (Thread.currentThread().isInterrupted())
              throw new IOException("Preparação interrompida");
            String folder = dir.getFileName().toString();
            if (preparedSource != null && !dir.equals(source)
                && (folder.equals("playerdata") || folder.equals("players") || folder.equals("stats")))
              return FileVisitResult.SKIP_SUBTREE;
            Files.createDirectories(destination.resolve(source.relativize(dir)));
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
              throws IOException {
            if (attrs.isSymbolicLink())
              throw new IOException("Links não são aceitos no mundo da partida");
            String filename = file.getFileName().toString();
            if (!filename.equals("session.lock")
                && !(preparedSource != null && (filename.equals("uid.dat") || filename.equals("level.dat_old"))))
              Files.copy(
                  file,
                  destination.resolve(source.relativize(file)),
                  StandardCopyOption.COPY_ATTRIBUTES);
            return FileVisitResult.CONTINUE;
          }
        });
  }

  private void erase(Path target) throws IOException {
    Path normalized = target.toAbsolutePath().normalize();
    boolean owned =
        normalized.equals(backup)
            || normalized.getParent().equals(storage)
                && normalized.getFileName().toString().startsWith("arena-template.tmp-")
            || normalized.getParent().equals(world.getParent())
                && normalized.getFileName().toString().startsWith(name + ".reset-");
    if (!owned) throw new IOException("Limpeza fora das pastas temporárias da sala");
    if (!Files.exists(target)) return;
    Files.walkFileTree(
        target,
        new SimpleFileVisitor<Path>() {
          @Override
          public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
              throws IOException {
            Files.delete(file);
            return FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult postVisitDirectory(Path dir, IOException error)
              throws IOException {
            if (error != null) throw error;
            Files.delete(dir);
            return FileVisitResult.CONTINUE;
          }
        });
  }

  @Override
  public void close() {
    worker.shutdownNow();
    try {
      worker.awaitTermination(5, TimeUnit.SECONDS);
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
    }
  }
}
