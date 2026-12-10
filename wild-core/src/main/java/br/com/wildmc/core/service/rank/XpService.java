package br.com.wildmc.core.service.rank;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.database.OperatorRepository;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

public final class XpService implements CommandExecutor, TabCompleter, AutoCloseable {
  private final WildCorePlugin plugin;
  private final RankRepository repository;
  private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
    Thread thread = new Thread(task, "wild-mode-xp"); thread.setDaemon(true); return thread;
  });
  public XpService(WildCorePlugin plugin) {
    this.plugin = plugin; repository = new RankRepository(plugin.database()::openConnection);
  }
  public RankRepository repository() { return repository; }
  public void start() throws java.sql.SQLException {
    repository.initialize();
    submit(() -> { repository.migrateHgProfiles(); return null; }).whenComplete((ignored, error) -> {
      if (error != null) plugin.getLogger().log(java.util.logging.Level.SEVERE, "Falha ao migrar XP antigo do HG", error);
    });
    plugin.getCommand("setxp").setExecutor(this); plugin.getCommand("setxp").setTabCompleter(this);
    plugin.getCommand("removexp").setExecutor(this); plugin.getCommand("removexp").setTabCompleter(this);
  }
  public <T> CompletableFuture<T> submit(Callable<T> task) {
    CompletableFuture<T> result = new CompletableFuture<>();
    try { worker.execute(() -> { try { result.complete(task.call()); } catch (Exception error) { result.completeExceptionally(error); } }); }
    catch (RejectedExecutionException error) { result.completeExceptionally(error); }
    return result;
  }
  @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!sender.hasPermission("wild.xp.set")) { sender.sendMessage("§cEsse comando não existe."); return true; }
    boolean remove = command.getName().equalsIgnoreCase("removexp");
    if (args.length != 3) { sender.sendMessage("§cUse /" + command.getName() + " <hg|academy> <jogador> <quantidade>."); return true; }
    final RankRepository.Mode mode;
    final long xp;
    try {
      mode = RankRepository.Mode.parse(args[0]);
      if (!args[2].matches("[0-9]{1,19}")) throw new IllegalArgumentException();
      xp = Long.parseLong(args[2]);
    } catch (IllegalArgumentException error) {
      sender.sendMessage("§cInforme hg ou academy e um XP inteiro maior ou igual a zero."); return true;
    }
    if (!args[1].matches("[A-Za-z0-9_]{3,16}")) { sender.sendMessage("§cNome de jogador inválido."); return true; }
    String target = args[1];
    submit(() -> {
      UUID id = new OperatorRepository(plugin.database()::openConnection).resolve(target);
      if (id == null) throw new IllegalArgumentException("Esse jogador ainda não entrou na network.");
      long total;
      if (remove) total = repository.remove(mode, id, xp);
      else { repository.set(mode, id, target, xp); total = xp; }
      return new AbstractMap.SimpleImmutableEntry<>(id, total);
    }).whenComplete((result, error) -> {
      if (!plugin.isEnabled()) return;
      Bukkit.getScheduler().runTask(plugin, () -> {
        if (error == null) {
          String verb = remove ? "reduzido para" : "definido para";
          sender.sendMessage("§aXP de " + target + " no " + mode.name() + " " + verb + " §e" + result.getValue() + "§a.");
          Player player = Bukkit.getPlayer(result.getKey());
          if (player != null && player != sender) player.sendMessage("§eSeu XP no " + mode.name() + " foi " + verb + " " + result.getValue() + ".");
        } else {
          Throwable cause = error instanceof CompletionException ? error.getCause() : error;
          sender.sendMessage(cause instanceof IllegalArgumentException ? "§c" + cause.getMessage() : "§cNão foi possível definir o XP.");
          if (!(cause instanceof IllegalArgumentException)) plugin.getLogger().log(java.util.logging.Level.WARNING, "Falha ao definir XP", cause);
        }
      });
    });
    return true;
  }
  @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
    if (!sender.hasPermission("wild.xp.set")) return Collections.emptyList();
    List<String> choices = new ArrayList<>();
    if (args.length == 1) choices.addAll(Arrays.asList("hg", "academy"));
    else if (args.length == 2) for (Player player : Bukkit.getOnlinePlayers()) choices.add(player.getName());
    else if (args.length == 3) choices.addAll(Arrays.asList("0", "100", "1000"));
    String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
    choices.removeIf(value -> !value.toLowerCase(Locale.ROOT).startsWith(prefix)); return choices;
  }
  @Override public void close() {
    worker.shutdown();
    try { if (!worker.awaitTermination(10, TimeUnit.SECONDS)) worker.shutdownNow(); }
    catch (InterruptedException error) { worker.shutdownNow(); Thread.currentThread().interrupt(); }
  }
}
