package br.com.wildmc.platform.leaderboard;

import java.util.*;

public final class LeaderboardState {
  public static final class Category {
    public final String id, title, label;

    public Category(String id, String title, String label) {
      if (id == null || id.isEmpty() || title == null || label == null)
        throw new IllegalArgumentException("Categoria inválida.");
      this.id = id;
      this.title = title;
      this.label = label;
    }
  }

  private final List<Category> categories;
  private final int pageSize, pages;
  private final Map<String, List<String>> results = new HashMap<>();
  private int category, page;

  public LeaderboardState(List<Category> categories, int pageSize, int pages) {
    if (categories.isEmpty() || pageSize <= 0 || pages <= 0 || (long) pageSize * pages > 1000)
      throw new IllegalArgumentException("Paginação inválida.");
    Set<String> ids = new HashSet<>();
    for (Category entry : categories)
      if (!ids.add(entry.id)) throw new IllegalArgumentException("Categoria repetida.");
    this.categories = Collections.unmodifiableList(new ArrayList<>(categories));
    this.pageSize = pageSize;
    this.pages = pages;
  }

  public String category() {
    return categories.get(category).id;
  }

  public int page() {
    return page;
  }

  public int pageSize() {
    return pageSize;
  }

  public void category(String id) {
    for (int i = 0; i < categories.size(); i++)
      if (categories.get(i).id.equals(id)) {
        category = i;
        page = 0;
        return;
      }
    throw new IllegalArgumentException("Categoria desconhecida: " + id);
  }

  public void nextPage() {
    page = (page + 1) % pages;
  }

  public void nextCategory() {
    category = (category + 1) % categories.size();
    page = 0;
  }

  public void results(Map<String, List<String>> values) {
    results.clear();
    for (Category entry : categories) {
      List<String> rows = values.getOrDefault(entry.id, Collections.emptyList());
      results.put(
          entry.id, new ArrayList<>(rows.subList(0, Math.min(rows.size(), pageSize * pages))));
    }
  }

  public List<String> lines() {
    List<String> lines = new ArrayList<>();
    lines.add("§e§lTOP " + (pageSize * pages) + " §7[" + (page + 1) + "/" + pages + "]");
    lines.add("§2§l" + categories.get(category).title);
    List<String> rows = results.getOrDefault(category(), Collections.emptyList());
    for (int i = 0; i < pageSize; i++) {
      int index = page * pageSize + i;
      lines.add(
          "§e" + (index + 1) + ". " + (index < rows.size() ? rows.get(index) : "§8Sem jogador..."));
    }
    return lines;
  }

  public List<String> selector() {
    List<String> lines = new ArrayList<>();
    lines.add("§2§lSELECIONE:");
    for (int i = 0; i < categories.size(); i++)
      lines.add((i == category ? "§a" : "§7") + categories.get(i).label);
    lines.add("§eClique para alterar!");
    return lines;
  }
}
