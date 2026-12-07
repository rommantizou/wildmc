package br.com.wildmc.core.shop;

import java.math.BigDecimal;
import java.util.List;

public final class ShopProduct {
  public boolean isClanTag() {
    return rank.startsWith("clan:");
  }

  public final String id, rank, name, term;
  public final int days;
  public final BigDecimal price;
  public final List<String> benefits;

  ShopProduct(
      String id,
      String rank,
      String name,
      String term,
      int days,
      BigDecimal price,
      List<String> benefits) {
    this.id = id;
    this.rank = rank;
    this.name = name;
    this.term = term;
    this.days = days;
    this.price = price;
    this.benefits = java.util.Collections.unmodifiableList(benefits);
  }
}
