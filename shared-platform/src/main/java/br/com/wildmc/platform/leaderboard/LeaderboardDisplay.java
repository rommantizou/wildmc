package br.com.wildmc.platform.leaderboard;

import br.com.wildmc.platform.entity.*;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.plugin.java.JavaPlugin;

public final class LeaderboardDisplay implements AutoCloseable {
  private final SharedEntities platform;
  private final JavaPlugin owner;
  private final LeaderboardState state;
  private final Consumer<String> changed;
  private final Hologram body;
  private Hologram selector;

  public LeaderboardDisplay(
      SharedEntities platform,
      JavaPlugin owner,
      Location anchor,
      List<LeaderboardState.Category> categories,
      String category,
      int pageSize,
      int pages,
      Consumer<String> changed) {
    this.platform = platform;
    this.owner = owner;
    this.changed = changed;
    state = new LeaderboardState(categories, pageSize, pages);
    state.category(category);
    body =
        platform.hologram(
            owner,
            anchor,
            layout(state.lines(), .25, true),
            (player, line) -> {
              state.nextPage();
              render();
              player.playSound(player.getLocation(), Sound.WOOD_CLICK, 1, 1);
            });
  }

  private List<TextLine> layout(List<String> texts, double spacing, boolean marker) {
    List<TextLine> lines = new ArrayList<>();
    for (int i = 0; i < texts.size(); i++)
      lines.add(new TextLine(-i * spacing, texts.get(i), marker));
    return lines;
  }

  public String category() {
    return state.category();
  }

  public void category(String category) {
    state.category(category);
    render();
  }

  public Hologram body() {
    return body;
  }

  public Hologram selector() {
    return selector;
  }

  public void results(Map<String, List<String>> values) {
    state.results(values);
    render();
  }

  public void moveSelector(Location location) {
    removeSelector();
    selector =
        platform.hologram(
            owner,
            location,
            layout(state.selector(), .3, false),
            (player, line) -> {
              state.nextCategory();
              render();
              changed.accept(state.category());
              player.playSound(player.getLocation(), Sound.WOOD_CLICK, 1, 1);
            });
  }

  public void removeSelector() {
    if (selector != null) selector.close();
    selector = null;
  }

  private void render() {
    List<String> lines = state.lines();
    for (int i = 0; i < lines.size(); i++) body.text(i, lines.get(i));
    if (selector != null) {
      List<String> labels = state.selector();
      for (int i = 0; i < labels.size(); i++) selector.text(i, labels.get(i));
    }
  }

  @Override
  public void close() {
    body.close();
    removeSelector();
  }
}
