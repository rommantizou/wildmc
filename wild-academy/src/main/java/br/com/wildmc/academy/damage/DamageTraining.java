package br.com.wildmc.academy.damage;

import br.com.wildmc.academy.WildAcademy;
import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.data.PlayerDataService;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.potion.*;

public final class DamageTraining implements Listener {
  private final WildAcademy plugin;
  private final PlayerDataService shared;
  private final File file;
  private final Map<UUID, Session> sessions = new HashMap<>();
  private final Map<UUID, Session> respawns = new HashMap<>();
  private final Map<UUID, UUID> dropped = new HashMap<>();
  private final Map<UUID, Object> departing = new HashMap<>();
  private final DamageArenaEditor editor;
  private DamageRegion region;
  private Location exit;
  private long tick;
  private boolean cocoaRecipe;

  public DamageTraining(WildAcademy plugin) {
    this.plugin = plugin;
    shared =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(PlayerDataService.class);
    file = new File(plugin.getDataFolder(), "damage-arena.yml");
    if (!file.isFile()) plugin.saveResource("damage-arena.yml", false);
    YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
    exit = location(config, "exit");
    if (config.getBoolean("arena.enabled")) {
      try {
        DamageRegion candidate = DamageRegion.load(config.getConfigurationSection("arena"));
        if (Bukkit.getWorld(candidate.world) != null && exit != null && !candidate.contains(exit))
          region = candidate;
        else
          plugin
              .getLogger()
              .warning("Damage desativado: configure uma arena e uma saída fora dela.");
      } catch (IllegalArgumentException exception) {
        plugin.getLogger().warning("Damage desativado: " + exception.getMessage());
      }
    }
    Bukkit.getPluginManager().registerEvents(this, plugin);
    editor = new DamageArenaEditor(plugin, this, file);
    Bukkit.getScheduler().runTaskTimer(plugin, this::update, 1L, 1L);
    boolean exists = false;
    Iterator<Recipe> recipes = Bukkit.recipeIterator();
    while (recipes.hasNext())
      if (cocoaRecipe(recipes.next())) {
        exists = true;
        break;
      }
    if (!exists)
      cocoaRecipe =
          Bukkit.addRecipe(
              new ShapelessRecipe(new ItemStack(Material.MUSHROOM_SOUP))
                  .addIngredient(Material.BOWL)
                  .addIngredient(Material.INK_SACK, 3));
  }

  private boolean cocoaRecipe(Recipe recipe) {
    if (!(recipe instanceof ShapelessRecipe)
        || recipe.getResult().getType() != Material.MUSHROOM_SOUP) return false;
    List<ItemStack> items = ((ShapelessRecipe) recipe).getIngredientList();
    if (items.size() != 2) return false;
    boolean bowl = false, cocoa = false;
    for (ItemStack item : items) {
      bowl |= item.getType() == Material.BOWL;
      cocoa |= item.getType() == Material.INK_SACK && item.getDurability() == 3;
    }
    return bowl && cocoa;
  }

  private Location location(YamlConfiguration config, String path) {
    World world = Bukkit.getWorld(config.getString(path + ".world", ""));
    if (world == null) return null;
    return new Location(
        world,
        config.getDouble(path + ".x"),
        config.getDouble(path + ".y"),
        config.getDouble(path + ".z"),
        (float) config.getDouble(path + ".yaw"),
        (float) config.getDouble(path + ".pitch"));
  }

  public boolean isTraining(Player player) {
    return sessions.containsKey(player.getUniqueId());
  }

  public boolean allowsDamage(EntityDamageEvent event) {
    Session session = sessions.get(event.getEntity().getUniqueId());
    return session != null
        && ((session.applying && event.getCause() == EntityDamageEvent.DamageCause.CUSTOM)
            || (session.settings.wither
                && event.getCause() == EntityDamageEvent.DamageCause.WITHER));
  }

  private void update() {
    tick++;
    if (region == null) return;
    for (Player player : Bukkit.getOnlinePlayers()) {
      if (!isTraining(player)
          && !respawns.containsKey(player.getUniqueId())
          && !player.isDead()
          && player.getGameMode() == GameMode.SURVIVAL
          && !editor.selecting(player)
          && !departing.containsKey(player.getUniqueId())
          && plugin.statsReady(player)
          && region.contains(player.getLocation())) start(player);
    }
    for (Session session : new ArrayList<>(sessions.values())) {
      Player player = session.player;
      if (!player.isOnline() || !region.contains(player.getLocation())) {
        finish(session, false, true);
        continue;
      }
      if (player.isDead()) continue;
      if (session.settings.drops && tick % 20 == 0)
        drop(
            session,
            player
                .getWorld()
                .dropItem(
                    player.getLocation().clone().add(0, 0.3, 0),
                    new ItemStack(Material.WOOD_SPADE)));
      if (tick >= session.nextDamage) {
        session.nextDamage = tick + session.settings.interval;
        session.applying = true;
        try {
          EntityDamageEvent event =
              new EntityDamageEvent(
                  player, EntityDamageEvent.DamageCause.CUSTOM, session.settings.damage());
          Bukkit.getPluginManager().callEvent(event);
          if (!event.isCancelled() && sessions.get(player.getUniqueId()) == session) {
            double remaining = player.getHealth() - event.getFinalDamage();
            if (remaining <= 0) defeat(session);
            else {
              player.setLastDamageCause(event);
              player.setHealth(Math.min(player.getMaxHealth(), remaining));
              player.playEffect(EntityEffect.HURT);
              player.playSound(player.getLocation(), Sound.HURT_FLESH, 1, 1);
            }
          }
        } finally {
          session.applying = false;
        }
      }
    }
  }

  private void start(Player player) {
    player.closeInventory();
    Session session =
        new Session(player, new DamageSettings(shared.get(player.getUniqueId(), "damage")));
    sessions.put(player.getUniqueId(), session);
    session.nextDamage = tick + session.settings.interval;
    player.setFlying(false);
    player.setAllowFlight(false);
    for (PotionEffect effect : player.getActivePotionEffects())
      player.removePotionEffect(effect.getType());
    player.setHealth(player.getMaxHealth());
    player.setFoodLevel(20);
    player.setFireTicks(0);
    player.getInventory().clear();
    player.getInventory().setContents(DamageKit.contents(session.settings));
    player.getInventory().setArmorContents(DamageKit.armor(session.settings.armor));
    player.getInventory().setHeldItemSlot(0);
    if (session.settings.wither)
      player.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, Integer.MAX_VALUE, 0), true);
    player.updateInventory();
    player.sendMessage("§aTreino de Damage iniciado!");
  }

  private void finish(Session session, boolean teleport, boolean record) {
    if (sessions.remove(session.player.getUniqueId()) != session) return;
    clearDrops(session);
    long duration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - session.started);
    if (record) saveRecord(session, duration);
    if (session.player.isOnline() && !session.player.isDead()) {
      session.restore();
      if (teleport && exit != null) session.player.teleport(exit);
      if (!session.defeated)
        session.player.sendMessage("§eTreino encerrado. §fTempo: §a" + format(duration));
    }
  }

  private void countDefeat(Session session) {
    if (session.defeated) return;
    session.defeated = true;
    plugin.damageDefeat(session.player);
    session.player.sendMessage("§cVocê morreu.");
    session.player.sendMessage("§c-2 XP");
  }

  private void defeat(Session session) {
    countDefeat(session);
    session.player.getWorld().strikeLightningEffect(session.player.getLocation());
    finish(session, true, true);
  }

  private static String format(long millis) {
    long seconds = millis / 1000;
    return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
  }

  private void saveRecord(Session session, long duration) {
    UUID id = session.player.getUniqueId();
    int level = session.settings.level;
    shared.update(
        id,
        "damage",
        data -> {
          if (duration > data.getLong("record-millis." + level, 0)) {
            data.set("record-millis." + level, duration);
            data.set("records." + level, format(duration));
          }
        });
  }

  private void drop(Session session, Item item) {
    session.items.removeIf(
        entry -> {
          if (entry.isValid()) return false;
          dropped.remove(entry.getUniqueId());
          return true;
        });
    if (session.items.size() >= 32) {
      Item old = session.items.remove(0);
      dropped.remove(old.getUniqueId());
      old.remove();
    }
    session.items.add(item);
    dropped.put(item.getUniqueId(), session.player.getUniqueId());
  }

  private void clearDrops(Session session) {
    for (Item item : session.items) {
      dropped.remove(item.getUniqueId());
      item.remove();
    }
    session.items.clear();
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void damage(EntityDamageEvent event) {
    if (event instanceof EntityDamageByEntityEvent) {
      Entity attacker = ((EntityDamageByEntityEvent) event).getDamager();
      if (attacker instanceof Projectile) {
        org.bukkit.projectiles.ProjectileSource shooter = ((Projectile) attacker).getShooter();
        if (shooter instanceof Player) attacker = (Player) shooter;
      }
      if (attacker instanceof Player && isTraining((Player) attacker)) {
        event.setCancelled(true);
        return;
      }
    }
    if (!(event.getEntity() instanceof Player) || !isTraining((Player) event.getEntity())) return;
    if (!allowsDamage(event)) {
      event.setCancelled(true);
      return;
    }
    Session session = sessions.get(event.getEntity().getUniqueId());
    if (!event.isCancelled() && event.getFinalDamage() >= session.player.getHealth()) {
      event.setCancelled(true);
      defeat(session);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void soup(PlayerInteractEvent event) {
    Session session = sessions.get(event.getPlayer().getUniqueId());
    if (session == null) return;
    if (event.getAction() != Action.RIGHT_CLICK_AIR
        && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
    event.setUseInteractedBlock(Event.Result.DENY);
    if (event.getItem() == null || event.getItem().getType() != Material.MUSHROOM_SOUP) return;
    event.setCancelled(true);
    Player player = event.getPlayer();
    if (player.getHealth() >= player.getMaxHealth()) return;
    player.setHealth(Math.min(player.getMaxHealth(), player.getHealth() + 7));
    ItemStack held = player.getItemInHand();
    if (held.getAmount() == 1) player.setItemInHand(new ItemStack(Material.BOWL));
    else {
      held.setAmount(held.getAmount() - 1);
      for (ItemStack remaining :
          player.getInventory().addItem(new ItemStack(Material.BOWL)).values())
        drop(session, player.getWorld().dropItem(player.getLocation(), remaining));
    }
    player.updateInventory();
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void pickup(PlayerPickupItemEvent event) {
    UUID owner = dropped.get(event.getItem().getUniqueId());
    if (owner != null
        && (!owner.equals(event.getPlayer().getUniqueId()) || !isTraining(event.getPlayer())))
      event.setCancelled(true);
    else if (isTraining(event.getPlayer()) && owner == null) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void dropped(PlayerDropItemEvent event) {
    Session session = sessions.get(event.getPlayer().getUniqueId());
    if (session != null) drop(session, event.getItemDrop());
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void container(InventoryOpenEvent event) {
    if (event.getPlayer() instanceof Player
        && isTraining((Player) event.getPlayer())
        && event.getInventory().getType() != InventoryType.CRAFTING) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void breakBlock(BlockBreakEvent event) {
    if (isTraining(event.getPlayer())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void placeBlock(BlockPlaceEvent event) {
    if (isTraining(event.getPlayer())) event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void quit(PlayerQuitEvent event) {
    departing.remove(event.getPlayer().getUniqueId());
    Session session = sessions.get(event.getPlayer().getUniqueId());
    if (session != null) finish(session, false, true);
    if (session != null && !event.getPlayer().isOnline() && !event.getPlayer().isDead())
      session.restore();
    Session dead = respawns.remove(event.getPlayer().getUniqueId());
    if (dead != null) dead.restoreInventory();
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void death(PlayerDeathEvent event) {
    Session session = sessions.remove(event.getEntity().getUniqueId());
    if (session == null) return;
    countDefeat(session);
    event.getEntity().getWorld().strikeLightningEffect(event.getEntity().getLocation());
    clearDrops(session);
    saveRecord(session, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - session.started));
    event.getDrops().clear();
    event.setDroppedExp(0);
    event.setKeepInventory(true);
    event.setKeepLevel(true);
    respawns.put(event.getEntity().getUniqueId(), session);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void respawn(PlayerRespawnEvent event) {
    Session session = respawns.remove(event.getPlayer().getUniqueId());
    if (session == null) return;
    if (exit != null) event.setRespawnLocation(exit);
    Bukkit.getScheduler()
        .runTask(
            plugin,
            () -> {
              if (session.player.isOnline()) session.restore();
            });
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void commands(PlayerCommandPreprocessEvent event) {
    if (isTraining(event.getPlayer())
        && event.getMessage().split(" ")[0].matches("(?i)/(?:[^:]+:)?(?:fly|wbuild)")) {
      event.setCancelled(true);
      event.getPlayer().sendMessage("§cSaia do treino antes de usar este comando.");
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void craft(CraftItemEvent event) {
    if (!(event.getWhoClicked() instanceof Player)) return;
    boolean cocoa = false;
    for (ItemStack item : event.getInventory().getMatrix())
      if (item != null && item.getType() == Material.INK_SACK && item.getDurability() == 3)
        cocoa = true;
    if (cocoa
        && event.getRecipe().getResult().getType() == Material.MUSHROOM_SOUP
        && !isTraining((Player) event.getWhoClicked())) event.setCancelled(true);
  }

  DamageRegion region() {
    return region;
  }

  Location exit() {
    return exit == null ? null : exit.clone();
  }

  void exit(Location at) {
    exit = at.clone();
  }

  int players() {
    return sessions.size();
  }

  void configure(DamageRegion candidate) {
    for (Session session : new ArrayList<>(sessions.values())) finish(session, true, false);
    region = candidate;
  }

  public void leave(Player player) {
    Session session = sessions.get(player.getUniqueId());
    if (session != null) finish(session, true, true);
    else player.sendMessage("§cVocê não está treinando Damage.");
  }

  void pause(Player player) {
    Session session = sessions.get(player.getUniqueId());
    if (session != null) finish(session, false, false);
  }

  public void prepareTransfer(Player player) {
    Object token = new Object();
    departing.put(player.getUniqueId(), token);
    Session session = sessions.get(player.getUniqueId());
    if (session != null) finish(session, true, true);
    Bukkit.getScheduler()
        .runTaskLater(plugin, () -> departing.remove(player.getUniqueId(), token), 300L);
  }

  public void close() {
    editor.close();
    for (Session session : new ArrayList<>(sessions.values())) finish(session, true, true);
    for (Session session : respawns.values()) session.restoreInventory();
    respawns.clear();
    if (cocoaRecipe) {
      Iterator<Recipe> recipes = Bukkit.recipeIterator();
      while (recipes.hasNext())
        if (cocoaRecipe(recipes.next())) {
          recipes.remove();
          break;
        }
    }
  }

  private static final class Session {
    final Player player;
    final DamageSettings settings;
    final ItemStack[] inventory, armor;
    final Collection<PotionEffect> effects;
    final int slot, food, fire;
    final float saturation;
    final double health;
    final boolean flight, flying;
    final List<Item> items = new ArrayList<>();
    final long started = System.nanoTime();
    long nextDamage;
    boolean applying;
    boolean defeated;

    Session(Player player, DamageSettings settings) {
      this.player = player;
      this.settings = settings;
      inventory = cloneItems(player.getInventory().getContents());
      armor = cloneItems(player.getInventory().getArmorContents());
      effects = new ArrayList<>(player.getActivePotionEffects());
      slot = player.getInventory().getHeldItemSlot();
      health = player.getHealth();
      food = player.getFoodLevel();
      saturation = player.getSaturation();
      flight = player.getAllowFlight();
      flying = player.isFlying();
      fire = player.getFireTicks();
    }

    static ItemStack[] cloneItems(ItemStack[] source) {
      ItemStack[] copy = new ItemStack[source.length];
      for (int i = 0; i < source.length; i++) if (source[i] != null) copy[i] = source[i].clone();
      return copy;
    }

    void restoreInventory() {
      player.setItemOnCursor(null);
      Inventory top = player.getOpenInventory().getTopInventory();
      if (top instanceof CraftingInventory) {
        CraftingInventory crafting = (CraftingInventory) top;
        crafting.setMatrix(new ItemStack[crafting.getMatrix().length]);
        crafting.setResult(null);
      }
      player.getInventory().setContents(inventory);
      player.getInventory().setArmorContents(armor);
      player.getInventory().setHeldItemSlot(slot);
    }

    void restore() {
      restoreInventory();
      player.closeInventory();
      for (PotionEffect effect : player.getActivePotionEffects())
        player.removePotionEffect(effect.getType());
      for (PotionEffect effect : effects) player.addPotionEffect(effect, true);
      player.setHealth(Math.max(1, Math.min(player.getMaxHealth(), health)));
      player.setFoodLevel(food);
      player.setSaturation(saturation);
      player.setFireTicks(fire);
      player.setNoDamageTicks(0);
      player.setFallDistance(0);
      player.setAllowFlight(flight);
      player.setFlying(flight && flying);
      player.updateInventory();
    }
  }
}
