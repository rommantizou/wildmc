package br.com.wildmc.academy;

import java.io.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;

final class DamageArenaEditor implements CommandExecutor, TabCompleter, Listener {
  private final WildAcademy plugin;
  private final DamageTraining training;
  private final File file;
  private final Map<UUID, Draft> drafts = new HashMap<>();
  private final Map<UUID, Integer> previews = new HashMap<>();

  DamageArenaEditor(WildAcademy plugin, DamageTraining training, File file) {
    this.plugin = plugin;
    this.training = training;
    this.file = file;
    plugin.getCommand("wdamage").setExecutor(this);
    plugin.getCommand("wdamage").setTabCompleter(this);
    Bukkit.getPluginManager().registerEvents(this, plugin);
  }

  private void help(CommandSender sender) {
    sender.sendMessage(
        "§e/wdamage"
            + " selecionar|ponto|desfazer|limpar|visualizar|pos1|pos2|saida|salvar|info|remover|sair");
    sender.sendMessage("§e/wdamage altura <mínima> <máxima> §7ou §e/wdamage altura auto");
  }

  @Override
  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (args.length == 1 && args[0].equalsIgnoreCase("sair") && sender instanceof Player) {
      training.leave((Player) sender);
      return true;
    }
    if (!sender.hasPermission("wild.academy.damage.admin")) {
      sender.sendMessage("§cEsse comando não existe.");
      return true;
    }
    if (args.length == 0) {
      help(sender);
      return true;
    }
    String action = args[0].toLowerCase(Locale.ROOT);
    if (!action.equals("altura") && args.length != 1) {
      help(sender);
      return true;
    }
    try {
      if (action.equals("info")) {
        DamageRegion region = training.region();
        sender.sendMessage(
            region == null
                ? "§eArena de Damage ainda não configurada."
                : "§aDamage: §f"
                    + region.world
                    + " §7| §f"
                    + region.description()
                    + " §7| §fAltura: "
                    + region.minY
                    + " a "
                    + region.maxY
                    + " §7| §fTreinando: "
                    + training.players());
        return true;
      }
      if (action.equals("remover")) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        config.set("arena", null);
        config.set("arena.enabled", false);
        config.save(file);
        training.configure(null);
        sender.sendMessage("§aArena de Damage removida.");
        return true;
      }
      if (!(sender instanceof Player)) {
        sender.sendMessage("§cDefina os pontos dentro do jogo.");
        return true;
      }
      Player player = (Player) sender;
      Draft draft = drafts.computeIfAbsent(player.getUniqueId(), id -> new Draft());
      Location at = player.getLocation();
      if (action.equals("limpar")) {
        drafts.remove(player.getUniqueId());
        stopPreview(player.getUniqueId());
        player.sendMessage("§aSeleção limpa. A arena salva foi mantida.");
      } else if (action.equals("selecionar")) {
        if (draft.clicking) {
          draft.clicking = false;
          player.sendMessage("§eSeleção por cliques pausada. Use visualizar ou salvar.");
        } else {
          if (!draft.blockMode && !draft.empty())
            throw new IllegalArgumentException(
                "Use limpar antes de trocar para seleção por blocos.");
          draft.world(at);
          draft.blockMode = true;
          draft.clicking = true;
          training.pause(player);
          player.sendMessage("§aClique esquerdo no chão: incluir bloco. Direito: remover bloco.");
          player.sendMessage(
              "§eMarque todos os blocos desejados; não há preenchimento automático. Depois use"
                  + " /wdamage salvar.");
        }
      } else if (action.equals("ponto")) {
        if (draft.blockMode)
          throw new IllegalArgumentException("Use limpar antes de marcar um contorno.");
        draft.world(at);
        if (!draft.polygon) {
          draft.points.clear();
          draft.corners = new Location[2];
          draft.polygon = true;
        }
        if (draft.points.size() >= 64)
          throw new IllegalArgumentException("O limite é de 64 pontos.");
        DamageRegion.Point point =
            new DamageRegion.Point(at.getBlockX() + 0.5, at.getBlockZ() + 0.5);
        for (DamageRegion.Point old : draft.points)
          if (old.x == point.x && old.z == point.z)
            throw new IllegalArgumentException(
                "Esse bloco já foi marcado. Salvar fecha o contorno automaticamente.");
        draft.points.add(point);
        stopPreview(player.getUniqueId());
        training.pause(player);
        player.sendMessage(
            "§aPonto #"
                + draft.points.size()
                + " marcado em §f"
                + at.getBlockX()
                + ", "
                + at.getBlockZ()
                + "§a. Siga o contorno em ordem.");
      } else if (action.equals("pos1") || action.equals("pos2")) {
        if (draft.blockMode)
          throw new IllegalArgumentException("Use limpar antes de marcar um retângulo.");
        draft.world(at);
        if (draft.polygon) {
          draft.points.clear();
          draft.corners = new Location[2];
          draft.polygon = false;
        }
        draft.corners[action.equals("pos1") ? 0 : 1] = at.clone();
        stopPreview(player.getUniqueId());
        training.pause(player);
        player.sendMessage(
            "§a"
                + action
                + " definida. A seleção retangular inclui os blocos das bordas e toda a altura"
                + " configurada.");
      } else if (action.equals("desfazer")) {
        if (draft.blockMode && !draft.blocks.isEmpty()) {
          Long last = null;
          for (Long key : draft.blocks) last = key;
          draft.blocks.remove(last);
        } else if (draft.polygon && !draft.points.isEmpty())
          draft.points.remove(draft.points.size() - 1);
        else if (!draft.polygon && draft.corners[1] != null) draft.corners[1] = null;
        else if (!draft.polygon && draft.corners[0] != null) draft.corners[0] = null;
        else throw new IllegalArgumentException("Não há pontos para desfazer.");
        stopPreview(player.getUniqueId());
        player.sendMessage("§aÚltimo ponto removido.");
      } else if (action.equals("altura")) {
        if (args.length == 2 && args[1].equalsIgnoreCase("auto")) {
          draft.minY = 0;
          draft.maxY = at.getWorld().getMaxHeight() - 1;
        } else if (args.length == 3) {
          int min, max;
          try {
            min = Integer.parseInt(args[1]);
            max = Integer.parseInt(args[2]);
          } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Informe duas alturas inteiras.");
          }
          if (min < 0 || max >= at.getWorld().getMaxHeight() || min > max)
            throw new IllegalArgumentException(
                "Use alturas de 0 a "
                    + (at.getWorld().getMaxHeight() - 1)
                    + ", com a mínima antes da máxima.");
          draft.minY = min;
          draft.maxY = max;
        } else {
          help(player);
          return true;
        }
        stopPreview(player.getUniqueId());
        player.sendMessage(
            "§aAltura da seleção: §f"
                + draft.minY
                + " a "
                + draft.maxY
                + "§a. Use salvar para aplicar.");
      } else if (action.equals("saida")) {
        if (training.region() != null && training.region().contains(at))
          throw new IllegalArgumentException("A saída deve ficar fora da arena.");
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        config.set("exit.world", at.getWorld().getName());
        config.set("exit.x", at.getX());
        config.set("exit.y", at.getY());
        config.set("exit.z", at.getZ());
        config.set("exit.yaw", at.getYaw());
        config.set("exit.pitch", at.getPitch());
        config.save(file);
        training.exit(at);
        player.sendMessage("§aSaída do Damage definida.");
      } else if (action.equals("salvar")) {
        DamageRegion candidate = draft.build();
        if (training.exit() == null || candidate.contains(training.exit()))
          throw new IllegalArgumentException("Defina /wdamage saida fora da área selecionada.");
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        candidate.save(config.createSection("arena"));
        config.set("arena.enabled", true);
        config.save(file);
        training.configure(candidate);
        drafts.remove(player.getUniqueId());
        player.sendMessage(
            "§aArena salva e ativada! §f"
                + candidate.description()
                + ", altura "
                + candidate.minY
                + " a "
                + candidate.maxY
                + ".");
      } else if (action.equals("visualizar")) {
        DamageRegion candidate = draft.empty() ? training.region() : draft.build();
        if (candidate == null)
          throw new IllegalArgumentException("Marque um contorno ou salve uma arena primeiro.");
        preview(player, candidate);
      } else help(player);
    } catch (IllegalArgumentException exception) {
      sender.sendMessage("§c" + exception.getMessage());
    } catch (IOException exception) {
      sender.sendMessage("§cNão foi possível salvar a arena.");
      plugin.getLogger().warning("Falha ao salvar damage-arena.yml: " + exception.getMessage());
    }
    return true;
  }

  private void preview(Player player, DamageRegion region) {
    if (!player.getWorld().getName().equals(region.world))
      throw new IllegalArgumentException("Vá para o mundo da seleção para visualizá-la.");
    stopPreview(player.getUniqueId());
    List<DamageRegion.Point> points = region.outline(192);
    Draft draft = drafts.get(player.getUniqueId());
    double height =
        draft != null && draft.blockMode && !Double.isNaN(draft.previewY)
            ? draft.previewY
            : player.getLocation().getY() + 0.15;
    BukkitRunnable task =
        new BukkitRunnable() {
          int frames;

          public void run() {
            if (!player.isOnline()
                || !player.getWorld().getName().equals(region.world)
                || frames++ >= 30) {
              previews.remove(player.getUniqueId());
              cancel();
              return;
            }
            for (DamageRegion.Point point : points) {
              net.minecraft.server.v1_8_R3.PacketPlayOutWorldParticles packet =
                  new net.minecraft.server.v1_8_R3.PacketPlayOutWorldParticles(
                      net.minecraft.server.v1_8_R3.EnumParticle.VILLAGER_HAPPY,
                      true,
                      (float) point.x,
                      (float) height,
                      (float) point.z,
                      0,
                      0,
                      0,
                      0,
                      1);
              ((org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer) player)
                  .getHandle()
                  .playerConnection
                  .sendPacket(packet);
            }
          }
        };
    int id = task.runTaskTimer(plugin, 0L, 10L).getTaskId();
    previews.put(player.getUniqueId(), id);
    player.sendMessage(
        "§aContorno visível por 15 segundos. Cada bloco selecionado inclui sua coluna vertical.");
  }

  private void stopPreview(UUID player) {
    Integer task = previews.remove(player);
    if (task != null) Bukkit.getScheduler().cancelTask(task);
  }

  boolean selecting(Player player) {
    Draft draft = drafts.get(player.getUniqueId());
    return player.hasPermission("wild.academy.damage.admin")
        && draft != null
        && (draft.clicking || !draft.empty());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void selectBlock(PlayerInteractEvent event) {
    Player player = event.getPlayer();
    Draft draft = drafts.get(player.getUniqueId());
    if (draft == null || !draft.clicking || !player.hasPermission("wild.academy.damage.admin"))
      return;
    event.setCancelled(true);
    if (event.getClickedBlock() == null
        || (event.getAction() != Action.LEFT_CLICK_BLOCK
            && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
    try {
      Location at = event.getClickedBlock().getLocation();
      draft.world(at);
      long key = DamageRegion.blockKey(at.getBlockX(), at.getBlockZ());
      if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
        if (draft.blocks.contains(key)) return;
        if (draft.blocks.size() >= 4096)
          throw new IllegalArgumentException("O limite é de 4096 blocos.");
        draft.blocks.add(key);
      } else if (!draft.blocks.remove(key)) return;
      stopPreview(player.getUniqueId());
      draft.previewY = at.getY() + 1.05;
      player.sendMessage("§aSeleção: §f" + draft.blocks.size() + " blocos§a.");
      if (!draft.blocks.isEmpty()) preview(player, draft.build());
    } catch (IllegalArgumentException exception) {
      player.sendMessage("§c" + exception.getMessage());
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void protectSelection(BlockBreakEvent event) {
    Draft draft = drafts.get(event.getPlayer().getUniqueId());
    if (draft != null
        && draft.clicking
        && event.getPlayer().hasPermission("wild.academy.damage.admin")) event.setCancelled(true);
  }

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    drafts.remove(event.getPlayer().getUniqueId());
    stopPreview(event.getPlayer().getUniqueId());
  }

  void close() {
    for (UUID id : new ArrayList<>(previews.keySet())) stopPreview(id);
    drafts.clear();
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    List<String> values = new ArrayList<>();
    if (args.length == 2
        && args[0].equalsIgnoreCase("altura")
        && sender.hasPermission("wild.academy.damage.admin")) values.add("auto");
    else if (args.length == 1)
      values.addAll(
          sender.hasPermission("wild.academy.damage.admin")
              ? Arrays.asList(
                  "selecionar",
                  "ponto",
                  "desfazer",
                  "limpar",
                  "visualizar",
                  "pos1",
                  "pos2",
                  "altura",
                  "saida",
                  "salvar",
                  "info",
                  "remover",
                  "sair")
              : Arrays.asList("sair"));
    String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
    values.removeIf(value -> !value.startsWith(prefix));
    return values;
  }

  private static final class Draft {
    String world;
    boolean polygon;
    boolean blockMode, clicking;
    double previewY = Double.NaN;
    final Set<Long> blocks = new LinkedHashSet<>();
    int minY = 0, maxY = 255;
    Location[] corners = new Location[2];
    final List<DamageRegion.Point> points = new ArrayList<>();

    void world(Location at) {
      if (world != null && !world.equals(at.getWorld().getName()))
        throw new IllegalArgumentException("Marque todos os pontos no mesmo mundo ou use limpar.");
      world = at.getWorld().getName();
    }

    boolean empty() {
      return blocks.isEmpty() && points.isEmpty() && corners[0] == null && corners[1] == null;
    }

    DamageRegion build() {
      if (blockMode) return new DamageRegion(world, blocks, minY, maxY);
      if (polygon) return new DamageRegion(world, points, minY, maxY);
      if (corners[0] == null || corners[1] == null)
        throw new IllegalArgumentException("Defina pos1 e pos2, ou marque o contorno com ponto.");
      return new DamageRegion(
          world,
          corners[0].getBlockX(),
          minY,
          corners[0].getBlockZ(),
          corners[1].getBlockX(),
          maxY,
          corners[1].getBlockZ());
    }
  }
}
