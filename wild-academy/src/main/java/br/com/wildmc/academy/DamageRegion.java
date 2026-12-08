package br.com.wildmc.academy;

import java.util.*;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

final class DamageRegion {
  static final class Point {
    final double x, z;

    Point(double x, double z) {
      this.x = x;
      this.z = z;
    }
  }

  final String world;
  final int minX, minY, minZ, maxX, maxY, maxZ;
  final List<Point> points;
  final Set<Long> blocks;

  static long blockKey(int x, int z) {
    return ((long) x << 32) | (z & 0xffffffffL);
  }

  DamageRegion(String world, Set<Long> blocks, int minY, int maxY) {
    if (world == null || world.isEmpty() || minY > maxY || blocks.isEmpty() || blocks.size() > 4096)
      throw new IllegalArgumentException("Selecione de 1 a 4096 blocos e uma altura válida.");
    this.world = world;
    this.minY = minY;
    this.maxY = maxY;
    this.blocks = Collections.unmodifiableSet(new LinkedHashSet<>(blocks));
    points = Collections.emptyList();
    int lx = Integer.MAX_VALUE, lz = lx, hx = Integer.MIN_VALUE, hz = hx;
    for (long key : blocks) {
      int x = (int) (key >> 32), z = (int) key;
      lx = Math.min(lx, x);
      lz = Math.min(lz, z);
      hx = Math.max(hx, x);
      hz = Math.max(hz, z);
    }
    minX = lx;
    minZ = lz;
    maxX = hx;
    maxZ = hz;
  }

  String description() {
    return blocks == null ? points.size() + " cantos" : blocks.size() + " blocos";
  }

  DamageRegion(String world, int x1, int y1, int z1, int x2, int y2, int z2) {
    this(
        world,
        Arrays.asList(
            new Point(Math.min(x1, x2), Math.min(z1, z2)),
            new Point((double) Math.max(x1, x2) + 1, Math.min(z1, z2)),
            new Point((double) Math.max(x1, x2) + 1, (double) Math.max(z1, z2) + 1),
            new Point(Math.min(x1, x2), (double) Math.max(z1, z2) + 1)),
        Math.min(y1, y2),
        Math.max(y1, y2));
  }

  DamageRegion(String world, List<Point> input, int minY, int maxY) {
    if (world == null || world.isEmpty() || minY > maxY)
      throw new IllegalArgumentException("Mundo ou altura inválidos.");
    List<Point> polygon = new ArrayList<>(input);
    if (polygon.size() > 3 && same(polygon.get(0), polygon.get(polygon.size() - 1)))
      polygon.remove(polygon.size() - 1);
    if (polygon.size() < 3 || polygon.size() > 64)
      throw new IllegalArgumentException("Marque de 3 a 64 cantos do contorno.");
    double area = 0, lx = Double.POSITIVE_INFINITY, lz = lx, hx = Double.NEGATIVE_INFINITY, hz = hx;
    for (int i = 0; i < polygon.size(); i++) {
      Point a = polygon.get(i), b = polygon.get((i + 1) % polygon.size());
      if (!Double.isFinite(a.x) || !Double.isFinite(a.z) || same(a, b))
        throw new IllegalArgumentException("Existem pontos repetidos ou inválidos.");
      area += a.x * b.z - b.x * a.z;
      lx = Math.min(lx, a.x);
      lz = Math.min(lz, a.z);
      hx = Math.max(hx, a.x);
      hz = Math.max(hz, a.z);
      for (int j = i + 1; j < polygon.size(); j++) {
        if (j == i + 1 || (i == 0 && j == polygon.size() - 1)) continue;
        if (crosses(a, b, polygon.get(j), polygon.get((j + 1) % polygon.size())))
          throw new IllegalArgumentException(
              "O contorno cruza a si mesmo. Use desfazer e corrija os pontos.");
      }
    }
    if (Math.abs(area) < 1e-8) throw new IllegalArgumentException("O contorno não possui área.");
    this.world = world;
    this.minY = minY;
    this.maxY = maxY;
    this.minX = (int) Math.floor(lx);
    this.minZ = (int) Math.floor(lz);
    this.maxX = (int) Math.floor(hx);
    this.maxZ = (int) Math.floor(hz);
    points = Collections.unmodifiableList(polygon);
    blocks = null;
  }

  private static boolean same(Point a, Point b) {
    return Math.abs(a.x - b.x) < 1e-8 && Math.abs(a.z - b.z) < 1e-8;
  }

  private static double side(Point a, Point b, Point p) {
    return (b.x - a.x) * (p.z - a.z) - (b.z - a.z) * (p.x - a.x);
  }

  private static boolean on(Point a, Point b, Point p) {
    return Math.abs(side(a, b, p)) < 1e-8
        && p.x >= Math.min(a.x, b.x) - 1e-8
        && p.x <= Math.max(a.x, b.x) + 1e-8
        && p.z >= Math.min(a.z, b.z) - 1e-8
        && p.z <= Math.max(a.z, b.z) + 1e-8;
  }

  private static boolean crosses(Point a, Point b, Point c, Point d) {
    double abC = side(a, b, c), abD = side(a, b, d), cdA = side(c, d, a), cdB = side(c, d, b);
    return (abC * abD < 0 && cdA * cdB < 0)
        || on(a, b, c)
        || on(a, b, d)
        || on(c, d, a)
        || on(c, d, b);
  }

  boolean contains(String world, double x, double y, double z) {
    if (!this.world.equals(world) || y < minY || y >= (double) maxY + 1) return false;
    if (blocks != null) return blocks.contains(blockKey((int) Math.floor(x), (int) Math.floor(z)));
    Point p = new Point(Math.floor(x) + 0.5, Math.floor(z) + 0.5);
    boolean inside = false;
    for (int i = 0, j = points.size() - 1; i < points.size(); j = i++) {
      Point a = points.get(j), b = points.get(i);
      if (on(a, b, p)) return true;
      if ((a.z > p.z) != (b.z > p.z) && p.x < (b.x - a.x) * (p.z - a.z) / (b.z - a.z) + a.x)
        inside = !inside;
    }
    return inside;
  }

  boolean contains(Location at) {
    return at != null
        && at.getWorld() != null
        && contains(at.getWorld().getName(), at.getX(), at.getY(), at.getZ());
  }

  static DamageRegion load(ConfigurationSection data) {
    if (data == null) throw new IllegalArgumentException("Arena sem configuração.");
    String world = data.getString("world", "world");
    int minY = data.getInt("height.min", 0), maxY = data.getInt("height.max", 255);
    if (data.isList("blocks")) {
      Set<Long> blocks = new LinkedHashSet<>();
      for (Map<?, ?> block : data.getMapList("blocks")) {
        if (!(block.get("x") instanceof Number) || !(block.get("z") instanceof Number))
          throw new IllegalArgumentException("Bloco inválido no arquivo.");
        blocks.add(
            blockKey(((Number) block.get("x")).intValue(), ((Number) block.get("z")).intValue()));
      }
      return new DamageRegion(world, blocks, minY, maxY);
    }
    if (!data.isList("points")) {
      if (!data.contains("min.x") || !data.contains("max.x"))
        throw new IllegalArgumentException("Arena sem pontos definidos.");
      return new DamageRegion(
          world,
          data.getInt("min.x"),
          minY,
          data.getInt("min.z"),
          data.getInt("max.x"),
          maxY,
          data.getInt("max.z"));
    }
    List<Point> points = new ArrayList<>();
    for (Map<?, ?> point : data.getMapList("points")) {
      if (!(point.get("x") instanceof Number) || !(point.get("z") instanceof Number))
        throw new IllegalArgumentException("Ponto inválido no arquivo.");
      points.add(
          new Point(
              ((Number) point.get("x")).doubleValue(), ((Number) point.get("z")).doubleValue()));
    }
    return new DamageRegion(world, points, minY, maxY);
  }

  void save(ConfigurationSection data) {
    data.set("world", world);
    data.set("height.min", minY);
    data.set("height.max", maxY);
    data.set("blocks", null);
    data.set("points", null);
    if (blocks != null) {
      List<Map<String, Integer>> saved = new ArrayList<>();
      for (long key : blocks) {
        Map<String, Integer> row = new LinkedHashMap<>();
        row.put("x", (int) (key >> 32));
        row.put("z", (int) key);
        saved.add(row);
      }
      data.set("blocks", saved);
      return;
    }
    List<Map<String, Double>> saved = new ArrayList<>();
    for (Point point : points) {
      Map<String, Double> row = new LinkedHashMap<>();
      row.put("x", point.x);
      row.put("z", point.z);
      saved.add(row);
    }
    data.set("points", saved);
  }

  List<Point> outline(int limit) {
    if (blocks != null) {
      List<Point> edges = new ArrayList<>();
      for (long key : blocks) {
        int x = (int) (key >> 32), z = (int) key;
        if (!blocks.contains(blockKey(x - 1, z))) edges.add(new Point(x, z + .5));
        if (!blocks.contains(blockKey(x + 1, z))) edges.add(new Point(x + 1, z + .5));
        if (!blocks.contains(blockKey(x, z - 1))) edges.add(new Point(x + .5, z));
        if (!blocks.contains(blockKey(x, z + 1))) edges.add(new Point(x + .5, z + 1));
      }
      if (edges.size() <= limit) return edges;
      List<Point> sampled = new ArrayList<>();
      for (int i = 0; i < limit; i++)
        sampled.add(edges.get((int) ((long) i * edges.size() / limit)));
      return sampled;
    }
    double total = 0;
    for (int i = 0; i < points.size(); i++) {
      Point a = points.get(i), b = points.get((i + 1) % points.size());
      total += Math.hypot(b.x - a.x, b.z - a.z);
    }
    List<Point> outline = new ArrayList<>();
    for (int i = 0; i < points.size(); i++) {
      Point a = points.get(i), b = points.get((i + 1) % points.size());
      int samples = Math.max(1, (int) Math.floor(limit * Math.hypot(b.x - a.x, b.z - a.z) / total));
      for (int j = 0; j < samples; j++)
        outline.add(new Point(a.x + (b.x - a.x) * j / samples, a.z + (b.z - a.z) * j / samples));
    }
    return outline;
  }
}
