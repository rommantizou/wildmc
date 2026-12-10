package br.com.wildmc.core.service.clan;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import br.com.wildmc.core.service.tag.PlayerSuffixService;
import br.com.wildmc.core.service.clan.ClanRepository.*;
import br.com.wildmc.core.service.clan.ClanRepository.Event;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

public final class ClanService implements Listener, CommandExecutor, TabCompleter, AutoCloseable {
  private final WildCorePlugin plugin;
  private final ClanRepository repository;
  private final Map<UUID, Membership> cache = new ConcurrentHashMap<>();
  private final Set<UUID> chatting = ConcurrentHashMap.newKeySet(), busy = ConcurrentHashMap.newKeySet();
  private final Map<UUID, Long> cooldown = new HashMap<>();
  private final Map<UUID, Confirmation> confirmations = new HashMap<>();
  private final Set<UUID> greetings = new HashSet<>();
  private final AtomicBoolean polling = new AtomicBoolean();
  private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
    Thread thread = new Thread(task, "wild-clans"); thread.setDaemon(true); return thread;
  });
  private long cursor, polls, lastWarning;
  private volatile boolean closed;
  private final int capacity;

  private static final class Confirmation {
    final UUID clan, target;
    final long until;
    Confirmation(UUID clan, UUID target) { this.clan = clan; this.target = target; until = System.currentTimeMillis() + 30000; }
  }

  public ClanService(WildCorePlugin plugin) {
    this.plugin = plugin;
    capacity = plugin.getConfig().getInt("clans.max-members", 20);
    repository = new ClanRepository(plugin.database()::openConnection,
        capacity,
        plugin.getConfig().getLong("clans.invite-seconds", 600) * 1000L);
  }

  public void start() throws java.sql.SQLException {
    repository.initialize(); cursor = repository.latestEvent();
    plugin.getCommand("clan").setExecutor(this); plugin.getCommand("clan").setTabCompleter(this);
    plugin.getCommand("cc").setExecutor(this);
    Bukkit.getPluginManager().registerEvents(this, plugin);
    for (Player player : Bukkit.getOnlinePlayers()) remember(player);
    Bukkit.getScheduler().runTaskTimer(plugin, this::poll, 1L, 20L);
  }

  public String name(UUID player) {
    Membership membership = cache.get(player); return membership == null ? "Nenhum" : membership.name;
  }

  public String tag(UUID player) {
    Membership membership = cache.get(player); return membership == null ? "" : membership.tag;
  }

  public void open(Player player) {
    player.closeInventory();
    onCommand(player, plugin.getCommand("clan"), "clan", new String[] {"ver"});
  }

  private boolean canCreate(Player player) {
    if (player.hasPermission("wild.clan.create")) return true;
    for (String rank : plugin.getConfig().getStringList("clans.staff-ranks"))
      if (player.hasPermission("wild.tag." + rank)) return true;
    br.com.wildmc.core.shop.ShopService shop = plugin.services().get(br.com.wildmc.core.shop.ShopService.class);
    for (String rank : plugin.getConfig().getStringList("clans.creation-ranks"))
      if (player.hasPermission("wild.tag." + rank) || shop.hasRank(player.getUniqueId(), rank)) return true;
    return false;
  }

  private void onMain(Runnable action) {
    if (!closed && plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> { if (!closed) action.run(); });
  }

  private void poll() {
    if (closed || !polling.compareAndSet(false, true)) return;
    List<UUID> players = new ArrayList<>();
    for (Player player : Bukkit.getOnlinePlayers()) players.add(player.getUniqueId());
    Set<UUID> notify = new HashSet<>(greetings); greetings.clear();
    worker.execute(() -> {
      try {
        Map<UUID, Membership> snapshot = repository.memberships(players);
        List<Event> events = repository.events(cursor);
        Map<UUID, Integer> invitations = new HashMap<>();
        for (UUID id : notify) invitations.put(id, repository.invites(id).size());
        if (++polls % 600 == 0) repository.cleanup();
        onMain(() -> {
          cache.keySet().retainAll(players);
          for (UUID id : players) {
            if (snapshot.containsKey(id)) cache.put(id, snapshot.get(id)); else cache.remove(id);
          }
          PlayerSuffixService suffixes = plugin.services().get(PlayerSuffixService.class);
          PlayerDataService data = plugin.services().get(PlayerDataService.class);
          for (UUID id : players) {
            Player player = Bukkit.getPlayer(id); if (player == null) continue;
            Membership member = snapshot.get(id);
            if (member == null) chatting.remove(id);
            boolean visible = data.get(id, "profile").getBoolean("prefs.clan-tag", true);
            suffixes.set(id, "clan", member == null || !visible ? "" : " §7[" + member.tag + "]");
            if (invitations.getOrDefault(id, 0) > 0)
              player.sendMessage("§eVocê possui convites de clan. Use §f/clan convites§e.");
          }
          for (Event event : events) for (UUID id : players) {
            Membership member = snapshot.get(id);
            boolean receives = event.recipient != null ? event.recipient.equals(id.toString())
                : member != null && member.clan.toString().equals(event.clan);
            Player player = receives ? Bukkit.getPlayer(id) : null;
            if (player != null) player.sendMessage(event.text);
          }
        });
        if (!events.isEmpty()) cursor = events.get(events.size() - 1).id;
      } catch (Exception error) {
        onMain(() -> greetings.addAll(notify));
        warn(error);
      } finally { polling.set(false); }
    });
  }

  private void warn(Exception error) {
    long now = System.currentTimeMillis();
    if (now - lastWarning > 30000) {
      lastWarning = now;
      plugin.getLogger().log(java.util.logging.Level.WARNING, "Falha ao sincronizar clans", error);
    }
  }

  private interface Request { List<String> run() throws Exception; }
  private void request(Player player, Request action) {
    UUID id = player.getUniqueId();
    if (!busy.add(id)) { player.sendMessage("§cAguarde a operação anterior do clan."); return; }
    worker.execute(() -> {
      try {
        List<String> response = action.run();
        onMain(() -> { if (player.isOnline()) for (String line : response) player.sendMessage(line); });
      } catch (Rejected error) {
        onMain(() -> { if (player.isOnline()) player.sendMessage("§c" + error.getMessage()); });
      } catch (Exception error) {
        warn(error);
        onMain(() -> { if (player.isOnline()) player.sendMessage("§cNão foi possível acessar os clans. Tente novamente."); });
      } finally { busy.remove(id); }
    });
  }

  private static List<String> message(String text) { return Collections.singletonList(text); }
  private static String normalize(String value) {
    switch (value.toLowerCase(Locale.ROOT)) {
      case "info": case "view": return "ver";
      case "members": return "membros";
      case "create": return "criar";
      case "delete": case "disband": return "apagar";
      case "leave": return "sair";
      case "invite": return "convidar";
      case "transfer": return "transferir";
      case "promote": return "promover";
      case "demote": return "rebaixar";
      case "kick": return "expulsar";
      case "invites": return "convites";
      case "accept": return "aceitar";
      case "deny": return "negar";
      default: return value.toLowerCase(Locale.ROOT);
    }
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) { sender.sendMessage("Use dentro do jogo."); return true; }
    Player player = (Player) sender; UUID actor = player.getUniqueId(); String playerName = player.getName();
    if (command.getName().equalsIgnoreCase("cc")) { sendChat(player, String.join(" ", args)); return true; }
    if (args.length == 0) { help(player); return true; }
    String action = normalize(args[0]);
    if (action.equals("criar")) {
      if (args.length != 3) return usage(player, "/clan criar <nome> <tag>");
      if (!canCreate(player)) { player.sendMessage("§cApenas VIPs e equipe podem criar clans."); return true; }
      request(player, () -> { repository.create(actor, playerName, args[1], args[2]); return message("§aClan criado com sucesso! Use §f/clan convidar <jogador>§a."); });
    } else if (action.equals("ver") || action.equals("membros")) {
      if (args.length > 2) return usage(player, "/clan " + action + " [clan]");
      request(player, () -> describe(repository.view(actor, args.length == 2 ? args[1] : null), action.equals("membros")));
    } else if (action.equals("convites")) {
      if (args.length != 1) return usage(player, "/clan convites");
      request(player, () -> {
        List<String> invites = repository.invites(actor);
        if (invites.isEmpty()) return message("§cVocê não possui convites de clan.");
        List<String> result = new ArrayList<>(); result.add("§aConvites de clan:");
        for (String invite : invites) result.add("§e" + invite);
        result.add("§7Use /clan aceitar <tag> ou /clan negar <tag>."); return result;
      });
    } else if (action.equals("aceitar") || action.equals("negar")) {
      if (args.length != 2) return usage(player, "/clan " + action + " <clan>");
      request(player, () -> { repository.answer(actor, playerName, args[1], action.equals("aceitar")); return message(action.equals("aceitar") ? "§aConvite aceito!" : "§eConvite negado."); });
    } else if (action.equals("sair")) {
      if (args.length != 1) return usage(player, "/clan sair");
      request(player, () -> { repository.leave(actor); return message("§eVocê saiu do clan."); });
    } else if (action.equals("convidar") || action.equals("promover") || action.equals("rebaixar") || action.equals("expulsar")) {
      if (args.length != 2) return usage(player, "/clan " + action + " <jogador>");
      request(player, () -> {
        UUID target = repository.resolvePlayer(args[1]);
        if (action.equals("convidar")) repository.invite(actor, target); else repository.manage(actor, target, action);
        return message(action.equals("convidar") ? "§aConvite enviado para " + args[1] + "." : "§aClan atualizado com sucesso.");
      });
    } else if (action.equals("apagar") || action.equals("transferir")) {
      boolean transfer = action.equals("transferir");
      if (transfer && (args.length < 2 || args.length > 3) || !transfer && args.length > 2)
        return usage(player, transfer ? "/clan transferir <jogador> [confirmar]" : "/clan apagar [confirmar]");
      boolean confirm = args.length == (transfer ? 3 : 2);
      if (confirm && !args[args.length - 1].equalsIgnoreCase("confirmar"))
        return usage(player, transfer ? "/clan transferir <jogador> confirmar" : "/clan apagar confirmar");
      Confirmation pending = confirmations.remove(actor);
      request(player, () -> {
        Clan clan = repository.view(actor, null);
        if (!actor.equals(clan.owner)) throw new Rejected("Apenas o líder pode fazer isso.");
        UUID target = transfer ? repository.resolvePlayer(args[1]) : null;
        if (transfer && (target.equals(actor) || clan.members.stream().noneMatch(m -> m.id.equals(target))))
          throw new Rejected("Selecione outro membro do seu clan.");
        if (!confirm) {
          onMain(() -> { if (player.isOnline()) confirmations.put(actor, new Confirmation(clan.id, target)); });
          return message("§eConfirme em 30 segundos: §f/clan " + action + (transfer ? " " + args[1] : "") + " confirmar");
        }
        if (pending == null || pending.until < System.currentTimeMillis() || !pending.clan.equals(clan.id) || !Objects.equals(pending.target, target))
          throw new Rejected("Confirmação expirada ou inválida. Repita o comando sem confirmar.");
        if (transfer) repository.manage(actor, target, "transferir"); else repository.disband(actor);
        return message(transfer ? "§aLiderança transferida." : "§eClan apagado.");
      });
    } else if (action.equals("chat")) {
      if (args.length > 1) { sendChat(player, String.join(" ", Arrays.copyOfRange(args, 1, args.length))); return true; }
      request(player, () -> {
        repository.view(actor, null);
        onMain(() -> {
          if (!player.isOnline()) return;
          boolean enabled = !chatting.remove(actor); if (enabled) chatting.add(actor);
          player.sendMessage(enabled ? "§aChat do clan ativado. Use /clan chat para sair." : "§eChat do clan desativado.");
        });
        return Collections.emptyList();
      });
    } else help(player);
    return true;
  }

  private static boolean usage(Player player, String command) { player.sendMessage("§cUse " + command + "."); return true; }
  private void sendChat(Player player, String text) {
    UUID actor = player.getUniqueId(); String name = player.getName();
    long now = System.currentTimeMillis(), previous = cooldown.getOrDefault(actor, 0L);
    if (now - previous < 750) { player.sendMessage("§cAguarde antes de enviar outra mensagem."); return; }
    cooldown.put(actor, now);
    request(player, () -> { repository.chat(actor, name, text); return Collections.emptyList(); });
  }

  private List<String> describe(Clan clan, boolean rosterOnly) {
    List<String> lines = new ArrayList<>();
    lines.add("§aClan §f" + clan.name + " §7[" + clan.tag + "]");
    if (!rosterOnly) {
      String owner = clan.members.stream().filter(m -> m.id.equals(clan.owner)).map(m -> m.name).findFirst().orElse("—");
      lines.add("§fLíder: §a" + owner);
      lines.add("§fCriado em: §7" + new java.text.SimpleDateFormat("dd/MM/yyyy").format(new Date(clan.created)));
      lines.add("§fMembros: §a" + clan.members.size() + "/" + capacity);
    }
    for (Member member : clan.members) lines.add("§7- §f" + member.name + " §7(" + roleName(member.role) + ")");
    return lines;
  }

  public static String roleName(Role role) {
    return role == Role.LEADER ? "Líder" : role == Role.ADMIN ? "Administrador" : "Membro";
  }

  private void help(Player player) {
    player.sendMessage("§cUso do /clan:");
    String[][] commands = {
      {"ver [clan]", "Veja as informações de um clan."}, {"membros [clan]", "Veja os membros de um clan."},
      {"criar <nome> <tag>", "Crie um clan."}, {"apagar", "Acabe com o seu clan."}, {"sair", "Saia do seu clan."},
      {"convidar <alvo>", "Convide jogadores para seu clan."}, {"transferir <alvo>", "Transfira a posse do clan para outro membro."},
      {"promover <alvo>", "Promova um membro do clan."}, {"rebaixar <alvo>", "Rebaixe um administrador do clan."},
      {"expulsar <alvo>", "Expulse um membro do clan."}, {"convites", "Visualize os convites recentes."},
      {"aceitar <clan>", "Aceite um convite de clan recebido."}, {"negar <clan>", "Negue um convite de clan recebido."},
      {"chat", "Entre em um bate-papo particular com seu clan."}
    };
    for (String[] command : commands) player.sendMessage("§c* /clan " + command[0] + " - §e" + command[1]);
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void chat(AsyncPlayerChatEvent event) {
    if (!chatting.contains(event.getPlayer().getUniqueId())) return;
    event.setCancelled(true);
    String text = event.getMessage(); Player player = event.getPlayer();
    onMain(() -> { if (player.isOnline()) sendChat(player, text); });
  }

  private void remember(Player player) {
    UUID id = player.getUniqueId(); String name = player.getName();
    greetings.add(id);
    if (!closed) worker.execute(() -> {
      try { repository.rememberMember(id, name); } catch (java.sql.SQLException error) { warn(error); }
    });
  }
  @EventHandler public void join(PlayerJoinEvent event) { remember(event.getPlayer()); }
  @EventHandler public void quit(PlayerQuitEvent event) {
    UUID id = event.getPlayer().getUniqueId();
    chatting.remove(id); cache.remove(id); confirmations.remove(id); greetings.remove(id); cooldown.remove(id);
  }

  @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
    if (!(sender instanceof Player)) return Collections.emptyList();
    List<String> choices = new ArrayList<>();
    if (args.length == 1) choices.addAll(Arrays.asList("ver", "membros", "criar", "apagar", "sair", "convidar", "transferir", "promover", "rebaixar", "expulsar", "convites", "aceitar", "negar", "chat"));
    else if (args.length == 2) {
      String action = normalize(args[0]);
      if (Arrays.asList("convidar", "transferir", "promover", "rebaixar", "expulsar").contains(action))
        for (Player player : Bukkit.getOnlinePlayers()) choices.add(player.getName());
      else if (action.equals("apagar")) choices.add("confirmar");
      else for (Membership membership : cache.values()) choices.add(membership.tag);
    } else if (args.length == 3 && normalize(args[0]).equals("transferir")) choices.add("confirmar");
    String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
    choices.removeIf(value -> !value.toLowerCase(Locale.ROOT).startsWith(prefix));
    return new ArrayList<>(new TreeSet<>(choices));
  }

  @Override public void close() {
    closed = true; worker.shutdown();
    try { if (!worker.awaitTermination(5, TimeUnit.SECONDS)) worker.shutdownNow(); }
    catch (InterruptedException error) { worker.shutdownNow(); Thread.currentThread().interrupt(); }
    cache.clear(); chatting.clear();
  }
}
