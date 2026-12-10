package br.com.wildmc.hg.room.match;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class MatchState {
  public enum Phase {
    WAITING,
    RUNNING,
    FINISHED
  }

  private Phase phase = Phase.WAITING;
  private final Set<UUID> alive = new HashSet<>();
  private boolean damage;
  private boolean pvp;
  private UUID winner;
  private final java.util.function.LongSupplier clock;
  private long invincibleUntil;

  public MatchState() {
    this(System::currentTimeMillis);
  }

  MatchState(java.util.function.LongSupplier clock) {
    this.clock = clock;
  }

  public int invincibilitySeconds() {
    if (phase != Phase.RUNNING) return 0;
    return (int) Math.max(0, (invincibleUntil - clock.getAsLong() + 999) / 1000);
  }

  public int aliveCount() {
    return alive.size();
  }

  public boolean start(Collection<UUID> players) {
    if (phase != Phase.WAITING || players.isEmpty()) return false;
    alive.addAll(players);
    phase = Phase.RUNNING;
    invincibleUntil = clock.getAsLong() + 120000;
    damage = true;
    pvp = true;
    resolve();
    return true;
  }

  public boolean eliminate(UUID player) {
    if (phase != Phase.RUNNING || !alive.remove(player)) return false;
    resolve();
    return true;
  }

  private void resolve() {
    if (alive.size() > 1) return;
    winner = alive.isEmpty() ? null : alive.iterator().next();
    phase = Phase.FINISHED;
    damage = false;
    pvp = false;
  }

  public boolean reset() {
    if (phase != Phase.FINISHED) return false;
    alive.clear();
    winner = null;
    invincibleUntil = 0;
    damage = false;
    pvp = false;
    phase = Phase.WAITING;
    return true;
  }

  public boolean toggleDamage() {
    return damage = !damage;
  }

  public boolean togglePvp() {
    return pvp = !pvp;
  }

  public boolean allowsDamage(boolean playerAttack) {
    return phase != Phase.FINISHED
        && invincibilitySeconds() == 0
        && (playerAttack ? pvp : damage);
  }

  public boolean alive(UUID player) {
    return alive.contains(player);
  }

  public Phase phase() {
    return phase;
  }

  public UUID winner() {
    return winner;
  }
}
