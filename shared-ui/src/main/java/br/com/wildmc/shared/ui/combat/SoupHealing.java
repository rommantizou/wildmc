package br.com.wildmc.shared.ui.combat;

import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

public final class SoupHealing implements Listener {
  private final Predicate<Player> active;

  public SoupHealing(Predicate<Player> active) {
    this.active = active;
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void use(PlayerInteractEvent event) {
    if (event.getAction() != Action.RIGHT_CLICK_AIR
        && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
    Player player = event.getPlayer();
    if (!active.test(player) || player.isDead()) return;
    ItemStack held = player.getItemInHand();
    if (held == null || held.getType() != Material.MUSHROOM_SOUP) return;
    event.setCancelled(true);
    if (player.getHealth() >= player.getMaxHealth()) return;
    player.setHealth(Math.min(player.getMaxHealth(), player.getHealth() + 7));
    if (held.getAmount() == 1) player.setItemInHand(new ItemStack(Material.BOWL));
    else {
      held.setAmount(held.getAmount() - 1);
      for (ItemStack leftover :
          player.getInventory().addItem(new ItemStack(Material.BOWL)).values())
        player.getWorld().dropItemNaturally(player.getLocation(), leftover);
    }
    player.updateInventory();
  }
}
