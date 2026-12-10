package br.com.wildmc.hg.room.world;

public final class MapRotation {
  private final String base;
  private final long seed;
  private final int count;
  private int index;
  private java.util.List<String> prepared;

  public static MapRotation prepared(String base, java.util.List<String> names, int index) {
    if (names.isEmpty() || names.size() > 20)
      throw new IllegalArgumentException("Configure entre 1 e 20 mapas prontos em maps.list");
    java.util.Set<String> unique = new java.util.HashSet<>();
    for (String name : names) {
      if (!name.matches("[a-z0-9_-]{1,16}") || !unique.add(name)
          || (base + "-ready-" + name).length() > 32)
        throw new IllegalArgumentException("Nome de mapa inválido ou repetido: " + name);
    }
    MapRotation rotation = new MapRotation(base, 0, names.size(), index);
    rotation.prepared = new java.util.ArrayList<>(names);
    return rotation;
  }

  public boolean prepared() {
    return prepared != null;
  }

  public String mapName() {
    return prepared() ? prepared.get(index) : worldName();
  }

  public MapRotation(String base, long seed, int count, int index) {
    if (base == null || !base.matches("[a-zA-Z0-9_-]{1,20}"))
      throw new IllegalArgumentException("terrain.world deve ter de 1 a 20 letras, números, _ ou -");
    if (count < 1 || count > 20)
      throw new IllegalArgumentException("terrain.maps.count deve estar entre 1 e 20");
    this.base = base;
    this.seed = seed;
    this.count = count;
    this.index = Math.floorMod(index, count);
  }

  public String worldName() {
    return prepared() ? base + "-ready-" + prepared.get(index) : base + "-v3-" + (index + 1);
  }

  public long seed() {
    long value = seed + 0x9e3779b97f4a7c15L * (index + 1);
    value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
    value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
    return value ^ (value >>> 31);
  }

  public int index() {
    return index;
  }

  public int count() {
    return count;
  }

  public boolean ownsWorld(String name) {
    return base.equals(name) || name != null
        && name.matches(java.util.regex.Pattern.quote(base) + "(?:-v[23]-[1-9][0-9]*|-ready-[a-z0-9_-]+)");
  }

  public void next() {
    index = (index + 1) % count;
  }
}
