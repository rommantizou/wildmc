package br.com.wildmc.platform.entity;

public final class TextLine {
  public final double offset;
  public final String text;
  public final boolean marker;

  public TextLine(double offset, String text, boolean marker) {
    if (!Double.isFinite(offset) || text == null)
      throw new IllegalArgumentException("Linha inválida.");
    this.offset = offset;
    this.text = text;
    this.marker = marker;
  }
}
