package br.com.wildmc.platform.entity;

public final class TextHitbox {
  private static final double PIXEL = 0.02666667;

  private TextHitbox() {}

  public static double labelHeight(boolean marker, boolean small) {
    return marker ? 0.5 : small ? 0.99375 : 2.475;
  }

  public static double intersect(
      double x,
      double y,
      double z,
      double dx,
      double dy,
      double dz,
      double lx,
      double ly,
      double lz,
      int pixels) {
    double horizontal = Math.sqrt(dx * dx + dz * dz);
    if (horizontal < 1e-8) return Double.NaN;
    double rx = dz / horizontal, rz = -dx / horizontal;
    double ux = -dy * dx / horizontal, uy = horizontal, uz = -dy * dz / horizontal;
    double ox = lx - x, oy = ly - y, oz = lz - z;
    double depth = ox * dx + oy * dy + oz * dz;
    if (depth < 0 || depth > 4.0) return Double.NaN;
    double across = Math.abs(ox * rx + oz * rz);
    double vertical = Math.abs(ox * ux + oy * uy + oz * uz - 4 * PIXEL);
    return across <= pixels * PIXEL / 2 + 0.035 && vertical <= 4.5 * PIXEL + 0.02
        ? depth
        : Double.NaN;
  }
}
