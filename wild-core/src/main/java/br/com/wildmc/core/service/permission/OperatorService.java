package br.com.wildmc.core.service.permission;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.database.OperatorRepository;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.*;

public final class OperatorService implements Listener, AutoCloseable {
  private final WildCorePlugin plugin;
  private final OperatorRepository repository;
  private final Map<UUID, Boolean> admissions = new ConcurrentHashMap<>();
  private final ExecutorService worker =
      Executors.newSingleThreadExecutor(
          task -> {
            Thread thread = new Thread(task, "wild-operators");
            thread.setDaemon(true);
            return thread;
          });
  private final AtomicBoolean refreshing = new AtomicBoolean();
  private volatile boolean closed;

  public OperatorService(WildCorePlugin plugin) {
    this.plugin = plugin;
    repository = new OperatorRepository(plugin.database()::openConnection);
  }

  public void start() throws SQLException {
    repository.initialize();
    for (OfflinePlayer player : Bukkit.getOperators())
      if (player.getName() != null) repository.importLocal(player.getUniqueId(), player.getName());
    apply(repository.all());
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 1L, 40L);
  }

  private void apply(Map<UUID, Boolean> operators) {
    for (Map.Entry<UUID, Boolean> entry : operators.entrySet()) {
      OfflinePlayer player = Bukkit.getOfflinePlayer(entry.getKey());
      if (player.isOp() != entry.getValue()) player.setOp(entry.getValue());
    }
  }

  private void refresh() {
    if (closed || !refreshing.compareAndSet(false, true)) return;
    worker.execute(
        () -> {
          try {
            Map<UUID, Boolean> operators = repository.all();
            if (!closed && plugin.isEnabled())
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      () -> {
                        if (!closed) apply(operators);
                      });
          } catch (SQLException error) {
            plugin.getLogger().warning("Não foi possível atualizar os operadores da network.");
          } finally {
            refreshing.set(false);
          }
        });
  }

  public CompletableFuture<Void> set(UUID id, String name, boolean enabled) {
    if (id == null || name == null || !name.matches("[A-Za-z0-9_]{1,16}"))
      throw new IllegalArgumentException("Jogador inválido");
    return CompletableFuture.runAsync(
        () -> {
          try {
            repository.set(id, name, enabled);
          } catch (SQLException error) {
            throw new CompletionException(error);
          }
        },
        worker);
  }

  @EventHandler(priority = EventPriority.LOW)
  public void preload(AsyncPlayerPreLoginEvent event) {
    if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
    try {
      repository.remember(event.getUniqueId(), event.getName());
      admissions.put(event.getUniqueId(), repository.enabled(event.getUniqueId()));
    } catch (SQLException error) {
      event.disallow(
          AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
          "§cNão foi possível carregar suas permissões. Reconecte.");
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void rejected(AsyncPlayerPreLoginEvent event) {
    if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED)
      admissions.remove(event.getUniqueId());
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void login(PlayerLoginEvent event) {
    Boolean enabled = admissions.remove(event.getPlayer().getUniqueId());
    if (enabled == null) {
      event.disallow(
          PlayerLoginEvent.Result.KICK_OTHER,
          "§cNão foi possível carregar suas permissões. Reconecte.");
      return;
    }
    if (event.getPlayer().isOp() != enabled) event.getPlayer().setOp(enabled);
  }

  private boolean command(CommandSender sender, String text) {
    String[] args = text.trim().split("\\s+");
    String label = args[0].toLowerCase(Locale.ROOT);
    if (label.startsWith("minecraft:") || label.startsWith("bukkit:"))
      label = label.substring(label.indexOf(':') + 1);
    if (!label.equals("op") && !label.equals("deop")) return false;
    boolean enabled = label.equals("op");
    if (!sender.hasPermission("minecraft.command." + label)) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length != 2 || !args[1].matches("[A-Za-z0-9_]{1,16}")) {
      sender.sendMessage("§cUso: /" + label + " <jogador>");
      return true;
    }
    String name = args[1];
    Player target = Bukkit.getPlayerExact(name);
    UUID onlineId = target == null ? null : target.getUniqueId();
    worker.execute(
        () -> {
          try {
            UUID id = onlineId != null ? onlineId : repository.resolve(name);
            if (id == null) {
              reply(sender, "§cEsse jogador precisa entrar na network primeiro.");
              return;
            }
            repository.set(id, name, enabled);
            if (!closed && plugin.isEnabled())
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      () -> {
                        if (closed) return;
                        Bukkit.getOfflinePlayer(id).setOp(enabled);
                        sender.sendMessage(
                            enabled
                                ? "§aOP concedido a " + name + " em toda a network."
                                : "§eOP removido de " + name + " em toda a network.");
                      });
          } catch (SQLException error) {
            reply(sender, "§cNão foi possível salvar o OP. Nenhuma alteração foi aplicada.");
          }
        });
    return true;
  }

  private void reply(CommandSender sender, String message) {
    if (!closed && plugin.isEnabled())
      Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage(message));
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void playerCommand(PlayerCommandPreprocessEvent event) {
    if (event.getMessage().startsWith("/")
        && command(event.getPlayer(), event.getMessage().substring(1))) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void console(ServerCommandEvent event) {
    if (command(event.getSender(), event.getCommand())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void remote(RemoteServerCommandEvent event) {
    if (command(event.getSender(), event.getCommand())) event.setCancelled(true);
  }

  @Override
  public void close() {
    closed = true;
    admissions.clear();
    worker.shutdown();
    try {
      if (!worker.awaitTermination(5, TimeUnit.SECONDS))
        plugin.getLogger().warning("Há atualizações de OP ainda em execução.");
    } catch (InterruptedException error) {
      Thread.currentThread().interrupt();
    }
  }
}
