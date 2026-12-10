package br.com.wildmc.shared.ui.visibility;

import br.com.wildmc.core.WildCorePlugin;
import br.com.wildmc.core.service.tag.TagService;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class PlayerVisibility implements Listener {
  private final org.bukkit.plugin.java.JavaPlugin plugin;

  public PlayerVisibility(org.bukkit.plugin.java.JavaPlugin plugin) {
    this.plugin = plugin;
  }

  private java.util.function.Predicate<Player> applies = player -> true;

  public void excludePlayers(java.util.function.Predicate<Player> excluded) { applies = excluded.negate(); }

  public void start() {
    Bukkit.getPluginManager().registerEvents(this, plugin);
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            () -> {
              for (Player viewer : Bukkit.getOnlinePlayers()) refresh(viewer);
            },
            1L,
            20L);
  }

  private void refresh(Player viewer) {
    if (!applies.test(viewer)) return;
    boolean off = shared().get(viewer.getUniqueId(), "visibility").getBoolean("hidden", false);
    TagService tags =
        ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
            .services()
            .get(TagService.class);
    for (Player target : Bukkit.getOnlinePlayers()) {
      if (target == viewer) continue;
      boolean visible = !off || tags.alwaysVisible(target);
      if (visible && !viewer.canSee(target)) viewer.showPlayer(target);
      else if (!visible && viewer.canSee(target)) viewer.hidePlayer(target);
    }
    int slot = -1;
    for (int i = 0; i < 36; i++) {
      if (visibilityItem(viewer.getInventory().getItem(i))) {
        slot = i;
        break;
      }
    }
    boolean cursor = visibilityItem(viewer.getItemOnCursor());
    if (slot < 0 && !cursor) return;
    ItemStack current = cursor ? viewer.getItemOnCursor() : viewer.getInventory().getItem(slot);
    String title = off ? "§fJogadores: §cOFF" : "§fJogadores: §aON";
    if (current != null
        && current.getType() == Material.INK_SACK
        && current.hasItemMeta()
        && title.equals(current.getItemMeta().getDisplayName())) return;
    ItemStack dye = new ItemStack(Material.INK_SACK, 1, (short) (off ? 8 : 10));
    ItemMeta meta = dye.getItemMeta();
    meta.setDisplayName(title);
    meta.setLore(
        Collections.singletonList(
            "§7Clique para " + (off ? "mostrar" : "ocultar") + " jogadores."));
    dye.setItemMeta(meta);
    if (cursor) viewer.setItemOnCursor(dye);
    else viewer.getInventory().setItem(slot, dye);
  }

  private boolean visibilityItem(ItemStack item) {
    if (item == null || item.getType() != Material.INK_SACK || !item.hasItemMeta()) return false;
    String name = item.getItemMeta().getDisplayName();
    return "§fJogadores: §aON".equals(name)
        || "§fJogadores: §cOFF".equals(name)
        || "§aVisibilidade dos jogadores".equals(name);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void use(PlayerInteractEvent e) {
    if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)
      return;
    ItemStack item = e.getItem();
    if (item == null || item.getType() != Material.INK_SACK || !item.hasItemMeta()) return;
    String name = item.getItemMeta().getDisplayName();
    if (!"§fJogadores: §aON".equals(name) && !"§fJogadores: §cOFF".equals(name)) return;
    e.setCancelled(true);
    UUID id = e.getPlayer().getUniqueId();
    org.bukkit.configuration.file.YamlConfiguration settings = shared().get(id, "visibility");
    long now = System.currentTimeMillis();
    long remaining = settings.getLong("next-toggle-at") - now;
    if (remaining > 0) {
      String seconds =
          java.math.BigDecimal.valueOf((remaining + 99) / 100, 1)
              .stripTrailingZeros()
              .toPlainString()
              .replace('.', ',');
      e.getPlayer().sendMessage("§cAguarde " + seconds + "s para fazer isso novamente.");
      return;
    }
    settings.set("hidden", !settings.getBoolean("hidden", false));
    settings.set("next-toggle-at", now + 3000);
    shared().put(id, "visibility", settings);
    refresh(e.getPlayer());
    e.getPlayer()
        .sendMessage(
            settings.getBoolean("hidden")
                ? "§cAgora você não está mais vendo os jogadores."
                : "§aAgora você está vendo os jogadores.");
  }

  private br.com.wildmc.core.service.data.PlayerDataService shared() {
    return ((WildCorePlugin) Bukkit.getPluginManager().getPlugin("wild-core"))
        .services()
        .get(br.com.wildmc.core.service.data.PlayerDataService.class);
  }

  @EventHandler
  public void disable(PluginDisableEvent e) {
    if (e.getPlugin() == plugin)
      for (Player viewer : Bukkit.getOnlinePlayers())
        for (Player target : Bukkit.getOnlinePlayers())
          if (!viewer.canSee(target)) viewer.showPlayer(target);
  }
}
