package br.com.wildmc.proxy.party;

import br.com.wildmc.proxy.WildProxyCore;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.chat.*;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.*;
import net.md_5.bungee.api.plugin.*;
import net.md_5.bungee.event.EventHandler;

public final class PartyService implements Listener {
  private static final long INVITE_TIME = 60000;
  private static final int LIMIT = 10;
  private final Plugin plugin;
  private final Map<UUID, Party> membership = new HashMap<>();
  private final Map<UUID, Map<UUID, Long>> invitations = new HashMap<>();
  private final Map<UUID, Long> disconnected = new HashMap<>();
  private final Map<UUID, Long> cooldown = new HashMap<>();
  private final Map<UUID, String> names = new HashMap<>();

  private static final class Party {
    UUID leader;
    boolean open;
    final LinkedHashSet<UUID> members = new LinkedHashSet<>();

    Party(UUID leader) {
      this.leader = leader;
      members.add(leader);
    }
  }

  public PartyService(Plugin plugin) {
    this.plugin = plugin;
  }

  public void start() {
    plugin.getProxy().registerChannel("wild:party");
    plugin.getProxy().getPluginManager().registerListener(plugin, this);
    plugin.getProxy().getPluginManager().registerCommand(plugin, new PartyCommand("party"));
    plugin.getProxy().getPluginManager().registerCommand(plugin, new PartyCommand("pc"));
    plugin.getProxy().getScheduler().schedule(plugin, this::expire, 5, 5, TimeUnit.SECONDS);
  }

  private final class PartyCommand extends Command implements TabExecutor {
    PartyCommand(String name) {
      super(name);
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
      if (sender instanceof ProxiedPlayer) handle((ProxiedPlayer) sender, getName(), args);
      else sender.sendMessage(TextComponent.fromLegacyText("Use dentro do jogo."));
    }

    @Override
    public Iterable<String> onTabComplete(CommandSender sender, String[] args) {
      if (!getName().equals("party")) return Collections.emptyList();
      List<String> result = new ArrayList<>();
      if (args.length == 1) {
        String prefix = args[0].toLowerCase(Locale.ROOT);
        for (String sub :
            Arrays.asList(
                "aceitar",
                "sair",
                "acabar",
                "expulsar",
                "membros",
                "teleportar",
                "entrar",
                "publica",
                "privada",
                "promover")) if (sub.startsWith(prefix)) result.add(sub);
      } else if (args.length == 2) {
        for (ProxiedPlayer player : plugin.getProxy().getPlayers())
          if (player
              .getName()
              .toLowerCase(Locale.ROOT)
              .startsWith(args[1].toLowerCase(Locale.ROOT))) result.add(player.getName());
      }
      return result;
    }
  }

  @EventHandler
  public void bridge(PluginMessageEvent event) {
    if (!event.getTag().equals("wild:party")) return;
    event.setCancelled(true);
    if (!(event.getSender() instanceof Server) || !(event.getReceiver() instanceof ProxiedPlayer))
      return;
    ProxiedPlayer player = (ProxiedPlayer) event.getReceiver();
    if (player.getServer() != event.getSender()) return;
    try {
      DataInputStream input = new DataInputStream(new ByteArrayInputStream(event.getData()));
      String command = input.readUTF(), arguments = input.readUTF();
      if (command.equals("party") || command.equals("pc"))
        handle(player, command, arguments.isEmpty() ? new String[0] : arguments.split(" +"));
    } catch (IOException exception) {
      plugin.getLogger().warning("Pedido de party inválido.");
    }
  }

  private void tell(ProxiedPlayer player, String text) {
    if (player != null && player.isConnected())
      player.sendMessage(TextComponent.fromLegacyText(text));
  }

  private String name(UUID id) {
    return names.getOrDefault(id, id.toString());
  }

  private void announce(Party party, String text) {
    for (UUID id : party.members) tell(plugin.getProxy().getPlayer(id), text);
  }

  private boolean leader(ProxiedPlayer player, Party party) {
    if (party == null) {
      tell(player, "§cVocê não está em uma party.");
      return false;
    }
    if (!party.leader.equals(player.getUniqueId())) {
      tell(player, "§cApenas o líder pode fazer isso.");
      return false;
    }
    return true;
  }

  private void help(ProxiedPlayer player) {
    tell(player, "§cUso da /Party:");
    String[][] lines = {
      {"<jogador>", "Convidar para party."},
      {"aceitar <jogador>", "Aceitar convite de party."},
      {"sair", "Saia da sua party."},
      {"acabar", "Acabe com a sua party."},
      {"expulsar <alvo>", "Expulsar membros da party."},
      {"membros", "Ver os membros da party."},
      {"teleportar", "Teleporte todos os membros da party para sua sala."},
      {"entrar <jogador>", "Entrar em uma party pública."},
      {"publica", "Abra sua party."},
      {"privada", "Feche sua party."},
      {"promover <jogador>", "Transfira a liderança."}
    };
    for (String[] line : lines) tell(player, "§c* /party " + line[0] + " §7- §e" + line[1]);
    tell(player, "§c* /pc <mensagem> §7- §eEnvie uma mensagem no bate-papo da party.");
  }

  synchronized void handle(ProxiedPlayer player, String command, String[] args) {
    expire();
    UUID self = player.getUniqueId();
    names.put(self, player.getName());
    Party party = membership.get(self);
    if (command.equals("pc")) {
      if (party == null) {
        tell(player, "§cVocê não está em uma party.");
        return;
      }
      if (args.length == 0) {
        tell(player, "§cUse /pc <mensagem>.");
        return;
      }
      String message = String.join(" ", args);
      if (message.length() > 256) {
        tell(player, "§cMensagem muito longa.");
        return;
      }
      if (!allow(self)) return;
      announce(party, "§d[Party] §f" + player.getName() + " §7» §f" + message.replace('§', ' '));
      return;
    }
    if (args.length == 0) {
      help(player);
      return;
    }
    String sub = args[0].toLowerCase(Locale.ROOT);
    if (sub.equals("help") || sub.equals("ajuda")) {
      help(player);
      return;
    }
    if (sub.equals("sair")) {
      if (party == null) tell(player, "§cVocê não está em uma party.");
      else {
        leave(self);
        tell(player, "§eVocê saiu da party.");
      }
      return;
    }
    if (sub.equals("acabar")) {
      if (leader(player, party)) dissolve(party, "§cA party foi desfeita pelo líder.");
      return;
    }
    if (sub.equals("membros")) {
      if (party == null) {
        tell(player, "§cVocê não está em uma party.");
        return;
      }
      tell(player, "§aMembros da party (" + party.members.size() + "/" + LIMIT + "):");
      for (UUID id : party.members)
        tell(
            player,
            (id.equals(party.leader) ? "§eLíder: " : "§fMembro: ")
                + name(id)
                + (plugin.getProxy().getPlayer(id) == null ? " §7(offline)" : " §a(online)"));
      return;
    }
    if (sub.equals("publica") || sub.equals("pública") || sub.equals("privada")) {
      if (party == null) {
        party = new Party(self);
        membership.put(self, party);
      }
      if (leader(player, party)) {
        party.open = !sub.equals("privada");
        announce(party, party.open ? "§aA party agora é pública." : "§eA party agora é privada.");
      }
      return;
    }
    if (sub.equals("teleportar")) {
      if (!leader(player, party) || !allow(self) || player.getServer() == null) return;
      ServerInfo destination = player.getServer().getInfo();
      for (UUID id : party.members) {
        ProxiedPlayer member = plugin.getProxy().getPlayer(id);
        if (member == null
            || member == player
            || member.getServer() == null
            || member.getServer().getInfo().equals(destination)) continue;
        member.connect(
            destination,
            (success, error) -> {
              if (plugin instanceof WildProxyCore && ((WildProxyCore) plugin).transferring(member))
                return;
              if (error != null || !Boolean.TRUE.equals(success))
                tell(member, "§cNão foi possível acompanhar o líder.");
            });
      }
      announce(party, "§eA party foi chamada para o servidor do líder.");
      return;
    }
    if (Arrays.asList("aceitar", "entrar", "expulsar", "promover", "convidar").contains(sub)
        && args.length != 2) {
      tell(player, "§cUse /party " + sub + " <jogador>.");
      return;
    }
    String targetName = args.length > 1 ? args[1] : args[0];
    ProxiedPlayer target = plugin.getProxy().getPlayer(targetName);
    if (target == null) {
      tell(player, "§cJogador não encontrado ou offline.");
      return;
    }
    UUID other = target.getUniqueId();
    names.put(other, target.getName());
    if (other.equals(self)) {
      tell(player, "§cVocê não pode usar essa ação em si mesmo.");
      return;
    }
    if (sub.equals("aceitar") || sub.equals("entrar")) {
      if (party != null) {
        tell(player, "§cVocê já está em uma party.");
        return;
      }
      Party destination = membership.get(other);
      if (destination == null) {
        tell(player, "§cEsse jogador não está em uma party.");
        return;
      }
      Map<UUID, Long> invites = invitations.get(self);
      if (sub.equals("aceitar")
          && (invites == null
              || invites.getOrDefault(destination.leader, 0L) < System.currentTimeMillis())) {
        tell(player, "§cVocê não possui um convite válido dessa party.");
        return;
      }
      if (sub.equals("entrar") && !destination.open) {
        tell(player, "§cEssa party é privada.");
        return;
      }
      if (destination.members.size() >= LIMIT) {
        tell(player, "§cEssa party está cheia.");
        return;
      }
      destination.members.add(self);
      membership.put(self, destination);
      invitations.remove(self);
      announce(destination, "§a" + player.getName() + " entrou na party.");
      return;
    }
    if (sub.equals("expulsar") || sub.equals("promover")) {
      if (!leader(player, party)) return;
      if (!party.members.contains(other)) {
        tell(player, "§cEsse jogador não está na sua party.");
        return;
      }
      if (sub.equals("expulsar")) {
        party.members.remove(other);
        membership.remove(other);
        announce(party, "§e" + target.getName() + " foi expulso da party.");
        tell(target, "§cVocê foi expulso da party.");
      } else {
        UUID previous = party.leader;
        party.leader = other;
        clearInvites(previous);
        announce(party, "§e" + target.getName() + " agora é o líder da party.");
      }
      return;
    }
    if (args.length > 1 && !sub.equals("convidar")) {
      help(player);
      return;
    }
    if (party != null && !leader(player, party)) return;
    if (membership.containsKey(other)) {
      tell(player, "§cEsse jogador já está em uma party.");
      return;
    }
    if (party != null && party.members.size() >= LIMIT) {
      tell(player, "§cSua party está cheia.");
      return;
    }
    if (!allow(self)) return;
    if (party == null) {
      party = new Party(self);
      membership.put(self, party);
    }
    Map<UUID, Long> invites = invitations.computeIfAbsent(other, id -> new HashMap<>());
    if (invites.getOrDefault(self, 0L) > System.currentTimeMillis()) {
      tell(player, "§cEsse jogador já possui um convite pendente.");
      return;
    }
    invites.put(self, System.currentTimeMillis() + INVITE_TIME);
    tell(player, "§aConvite enviado para " + target.getName() + ".");
    TextComponent invite =
        new TextComponent(
            TextComponent.fromLegacyText(
                "§e"
                    + player.getName()
                    + " convidou você para uma party. §a[Clique para aceitar]"));
    invite.setClickEvent(
        new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/party aceitar " + player.getName()));
    invite.setHoverEvent(
        new HoverEvent(
            HoverEvent.Action.SHOW_TEXT,
            TextComponent.fromLegacyText("§eO convite expira em 60 segundos.")));
    target.sendMessage(invite);
  }

  private boolean allow(UUID id) {
    long now = System.currentTimeMillis();
    if (cooldown.getOrDefault(id, 0L) > now) {
      tell(plugin.getProxy().getPlayer(id), "§cAguarde um instante.");
      return false;
    }
    cooldown.put(id, now + 1000);
    return true;
  }

  private void clearInvites(UUID leader) {
    for (Map<UUID, Long> invites : invitations.values()) invites.remove(leader);
  }

  private void dissolve(Party party, String message) {
    announce(party, message);
    for (UUID id : party.members) membership.remove(id);
    clearInvites(party.leader);
    party.members.clear();
  }

  private void leave(UUID id) {
    Party party = membership.remove(id);
    if (party == null) return;
    party.members.remove(id);
    if (party.members.isEmpty()) {
      clearInvites(party.leader);
      return;
    }
    announce(party, "§e" + name(id) + " saiu da party.");
    if (party.leader.equals(id)) {
      clearInvites(id);
      party.leader = party.members.iterator().next();
      announce(party, "§e" + name(party.leader) + " agora é o líder da party.");
    }
  }

  @EventHandler
  public synchronized void disconnect(PlayerDisconnectEvent event) {
    UUID id = event.getPlayer().getUniqueId();
    if (membership.containsKey(id)) disconnected.put(id, System.currentTimeMillis() + 60000);
    cooldown.remove(id);
  }

  @EventHandler
  public synchronized void login(PostLoginEvent event) {
    UUID id = event.getPlayer().getUniqueId();
    disconnected.remove(id);
    names.put(id, event.getPlayer().getName());
  }

  private synchronized void expire() {
    long now = System.currentTimeMillis();
    for (Map<UUID, Long> invites : invitations.values())
      invites.values().removeIf(until -> until < now);
    invitations.values().removeIf(Map::isEmpty);
    Iterator<Map.Entry<UUID, Long>> iterator = disconnected.entrySet().iterator();
    while (iterator.hasNext()) {
      Map.Entry<UUID, Long> entry = iterator.next();
      if (entry.getValue() < now) {
        leave(entry.getKey());
        iterator.remove();
      }
    }
    cooldown.values().removeIf(until -> until < now);
    names
        .keySet()
        .removeIf(id -> !membership.containsKey(id) && plugin.getProxy().getPlayer(id) == null);
  }
}
