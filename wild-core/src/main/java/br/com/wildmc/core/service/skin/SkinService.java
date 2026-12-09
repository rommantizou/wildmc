package br.com.wildmc.core.service.skin;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

public final class SkinService implements Listener, AutoCloseable {
  private final WildCorePlugin plugin;
  private final PlayerDataService data;
  private final SkinProfiles profiles;
  private final List<SkinTexture> initial = new ArrayList<>();
  private final Set<SkinTexture> initialCatalog = new HashSet<>();
  private final Map<UUID, Session> sessions = new HashMap<>();

  private static final class Session {
    final Player player;
    final SkinTexture original;
    SkinState state;
    CompletableFuture<Void> pending;

    Session(Player player, SkinTexture original, SkinState state) {
      this.player = player;
      this.original = original;
      this.state = state;
    }
  }

  public SkinService(WildCorePlugin plugin) throws ReflectiveOperationException {
    this.plugin = plugin;
    data = plugin.services().get(PlayerDataService.class);
    profiles = new SkinProfiles();
    try (InputStreamReader reader =
        new InputStreamReader(plugin.getResource("initial-skins.yml"), StandardCharsets.UTF_8)) {
      YamlConfiguration catalog = YamlConfiguration.loadConfiguration(reader);
      for (String key : catalog.getKeys(false)) {
        SkinTexture texture = SkinTexture.read(catalog, key);
        if (texture != null) initial.add(texture);
      }
    } catch (Exception exception) {
      throw new IllegalStateException("Falha ao carregar biblioteca inicial de skins", exception);
    }
    if (initial.isEmpty()) throw new IllegalStateException("Biblioteca inicial de skins vazia.");
    initialCatalog.addAll(initial);
    Bukkit.getPluginManager().registerEvents(this, plugin);
    for (Player player : Bukkit.getOnlinePlayers()) attach(player);
  }

  @EventHandler(priority = EventPriority.NORMAL)
  public void prepare(AsyncPlayerPreLoginEvent event) {
    if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
    UUID id = event.getUniqueId();
    UUID offline =
        UUID.nameUUIDFromBytes(
            ("OfflinePlayer:" + event.getName()).getBytes(StandardCharsets.UTF_8));
    try {
      YamlConfiguration row = data.get(id, "skin");
      SkinState state = SkinState.read(row, initialCatalog::contains);
      boolean needsInitial =
          offline.equals(id)
              && state.initial == null
              && (row.getBoolean("initial-assigned")
                  || data.get(id, "profile").getKeys(false).isEmpty());
      SkinTexture chosen =
          needsInitial ? initial.get(ThreadLocalRandom.current().nextInt(initial.size())) : null;
      if (row.getInt("state-version") < 1 || needsInitial)
        data.update(
            id,
            "skin",
            current -> {
              SkinState updated = SkinState.read(current, initialCatalog::contains);
              if (chosen != null && updated.initial == null) updated = updated.withInitial(chosen);
              updated.write(current);
            });
    } catch (RuntimeException exception) {
      event.disallow(
          AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
          "§cNão foi possível preparar sua skin. Tente novamente.");
    }
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void login(PlayerLoginEvent event) {
    if (event.getResult() != PlayerLoginEvent.Result.ALLOWED) return;
    try {
      attach(event.getPlayer());
    } catch (ReflectiveOperationException | RuntimeException exception) {
      plugin
          .getLogger()
          .log(
              java.util.logging.Level.WARNING,
              "Falha ao aplicar skin de " + event.getPlayer().getUniqueId(),
              exception);
      event.disallow(
          PlayerLoginEvent.Result.KICK_OTHER,
          "§cNão foi possível carregar sua skin. Tente novamente.");
    }
  }

  private void attach(Player player) throws ReflectiveOperationException {
    SkinTexture original = profiles.read(player);
    SkinState state =
        SkinState.read(data.get(player.getUniqueId(), "skin"), initialCatalog::contains);
    sessions.put(player.getUniqueId(), new Session(player, original, state));
    profiles.apply(player, state.effective(original));
  }

  public boolean hasCustomSkin(Player player) {
    Session session = sessions.get(player.getUniqueId());
    return session != null && session.player == player && session.state.custom != null;
  }

  public boolean updating(Player player) {
    Session session = sessions.get(player.getUniqueId());
    return session != null && session.pending != null;
  }

  public CompletableFuture<Void> select(Player player, SkinTexture texture) {
    if (texture == null || !texture.signed())
      throw new IllegalArgumentException("A skin precisa de uma textura assinada.");
    return change(player, texture);
  }

  public CompletableFuture<Void> restore(Player player) {
    return change(player, null);
  }

  private CompletableFuture<Void> change(Player player, SkinTexture texture) {
    if (!Bukkit.isPrimaryThread())
      throw new IllegalStateException("Altere skins na thread do servidor.");
    Session session = sessions.get(player.getUniqueId());
    if (session == null || session.player != player)
      throw new IllegalStateException("Skin do jogador ainda não carregada.");
    if (session.pending != null) throw new IllegalStateException("Aguarde a alteração anterior.");
    CompletableFuture<Void> result = new CompletableFuture<>();
    session.pending = result;
    try {
      data.update(
              player.getUniqueId(),
              "skin",
              row -> SkinState.read(row, initialCatalog::contains).withCustom(texture).write(row))
          .whenComplete(
              (ignored, failure) -> {
                if (!plugin.isEnabled()) {
                  result.completeExceptionally(new CancellationException("Core encerrado."));
                  return;
                }
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        () -> {
                          if (sessions.get(player.getUniqueId()) != session || !player.isOnline()) {
                            result.completeExceptionally(
                                new CancellationException("Sessão encerrada."));
                            return;
                          }
                          session.pending = null;
                          if (failure != null) {
                            result.completeExceptionally(failure);
                            return;
                          }
                          try {
                            session.state =
                                SkinState.read(
                                    data.get(player.getUniqueId(), "skin"),
                                    initialCatalog::contains);
                            profiles.apply(player, session.state.effective(session.original));
                            result.complete(null);
                          } catch (ReflectiveOperationException | RuntimeException exception) {
                            result.completeExceptionally(exception);
                          }
                        });
              });
    } catch (RuntimeException exception) {
      session.pending = null;
      result.completeExceptionally(exception);
    }
    return result;
  }

  private void forget(Player player) {
    Session session = sessions.get(player.getUniqueId());
    if (session == null || session.player != player) return;
    sessions.remove(player.getUniqueId());
    if (session.pending != null)
      session.pending.completeExceptionally(new CancellationException("Sessão encerrada."));
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    forget(event.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void rejected(PlayerLoginEvent event) {
    if (event.getResult() != PlayerLoginEvent.Result.ALLOWED) forget(event.getPlayer());
  }

  @Override
  public void close() {
    for (Session session : new ArrayList<>(sessions.values())) forget(session.player);
  }
}
