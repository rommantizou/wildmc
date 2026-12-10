package br.com.wildmc.duels.room;
import br.com.wildmc.duels.model.DuelsMode;
import java.util.Locale;

/** Shared mode rules; every backend runs the same match lifecycle. */
public final class RoomMode {
  private RoomMode() {}
  public static DuelsMode parse(String value) {
    DuelsMode mode=DuelsMode.find(value);
    if(mode!=DuelsMode.GLADIATOR&&mode!=DuelsMode.SIMULATOR&&mode!=DuelsMode.DIGGER&&mode!=DuelsMode.FAST_TRAP)
      throw new IllegalArgumentException("Modo de sala inválido: "+value);
    return mode;
  }
  public static int template(DuelsMode mode) {
    switch(mode) {
      case GLADIATOR:return 5;
      case SIMULATOR:return 6;
      case DIGGER:return 4;
      case FAST_TRAP:return 0;
      default:throw new IllegalArgumentException("Modo sem kit de sala: "+mode);
    }
  }
  public static String title(DuelsMode mode) {
    return mode==DuelsMode.SIMULATOR?"HG SIMULATOR":mode.title.toUpperCase(Locale.ROOT);
  }
}
