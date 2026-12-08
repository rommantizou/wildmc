package br.com.wildmc.core.database;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import org.bukkit.configuration.file.YamlConfiguration;

public final class PlayerDataStore implements AutoCloseable {
  private final PlayerDataRepository repository;
  private final BiConsumer<UUID, Throwable> failure;
  private final Map<UUID, Entry> cache = new ConcurrentHashMap<>();
  private final ThreadPoolExecutor worker;

  private static final class Entry {
    final Map<String, String> values = new HashMap<>();
    final Map<String, Long> revisions = new HashMap<>();
    boolean failed;
  }

  public PlayerDataStore(PlayerDataRepository repository, BiConsumer<UUID, Throwable> failure) {
    this.repository = repository;
    this.failure = failure;
    worker =
        new ThreadPoolExecutor(
            1,
            1,
            0,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(4096),
            task -> {
              Thread thread = new Thread(task, "wild-player-data");
              thread.setDaemon(true);
              return thread;
            });
  }

  public CompletableFuture<Void> load(UUID player) {
    return submit(
        () -> {
          Entry entry = new Entry();
          entry.values.putAll(repository.read(player));
          cache.put(player, entry);
          return null;
        });
  }

  public YamlConfiguration get(UUID player, String namespace) {
    Entry entry = cache.get(player);
    if (entry == null) throw new IllegalStateException("Dados do jogador ainda não carregados.");
    synchronized (entry) {
      if (entry.failed)
        throw new IllegalStateException("Falha de persistência nos dados do jogador.");
      return PlayerDataRepository.decode(entry.values.get(namespace));
    }
  }

  public CompletableFuture<Void> update(
      UUID player, String namespace, Consumer<YamlConfiguration> change) {
    if (!namespace.matches("[a-z0-9-]{1,32}"))
      throw new IllegalArgumentException("Categoria de dados inválida.");
    Entry entry = cache.get(player);
    if (entry == null) throw new IllegalStateException("Dados do jogador ainda não carregados.");
    synchronized (entry) {
      if (entry.failed)
        throw new IllegalStateException("Falha de persistência nos dados do jogador.");
      YamlConfiguration optimistic = PlayerDataRepository.decode(entry.values.get(namespace));
      change.accept(optimistic);
      String previous = entry.values.put(namespace, optimistic.saveToString());
      long revision = entry.revisions.getOrDefault(namespace, 0L) + 1;
      entry.revisions.put(namespace, revision);
      CompletableFuture<Void> saved =
          submit(
              () -> {
                String payload = repository.update(player, namespace, change);
                synchronized (entry) {
                  if (entry.revisions.get(namespace) == revision)
                    entry.values.put(namespace, payload);
                }
                return null;
              });
      saved.whenComplete(
          (ignored, exception) -> {
            if (exception == null) return;
            synchronized (entry) {
              entry.failed = true;
              if (entry.revisions.get(namespace) == revision) {
                if (previous == null) entry.values.remove(namespace);
                else entry.values.put(namespace, previous);
              }
            }
            failure.accept(player, exception);
          });
      return saved;
    }
  }

  public CompletableFuture<Void> flush() {
    return submit(() -> null);
  }

  public CompletableFuture<Void> flush(UUID player) {
    return submit(
        () -> {
          Entry entry = cache.get(player);
          if (entry == null)
            throw new IllegalStateException("Dados do jogador não estão disponíveis.");
          synchronized (entry) {
            if (entry.failed)
              throw new IllegalStateException("Há dados do jogador que não foram gravados.");
          }
          return null;
        });
  }

  public void evict(UUID player) {
    Entry entry = cache.get(player);
    flush()
        .thenRun(
            () -> {
              if (entry != null) cache.remove(player, entry);
            });
  }

  public <T> CompletableFuture<T> submit(Callable<T> action) {
    CompletableFuture<T> result = new CompletableFuture<>();
    try {
      worker.execute(
          () -> {
            try {
              result.complete(action.call());
            } catch (Exception exception) {
              result.completeExceptionally(exception);
            }
          });
    } catch (RejectedExecutionException exception) {
      result.completeExceptionally(exception);
    }
    return result;
  }

  @Override
  public void close() {
    worker.shutdown();
    try {
      if (!worker.awaitTermination(20, TimeUnit.SECONDS))
        throw new IllegalStateException("Há gravações de jogadores pendentes após 20 segundos.");
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Gravação de jogadores interrompida.", exception);
    }
    cache.clear();
  }
}
