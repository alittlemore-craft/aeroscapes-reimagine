package dev.aeroscapes.movement;

import dev.aeroscapes.equipment.ReforgeProfiles;
import io.github.alittlemorecraft.endurance.rope.ClimbingGearEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "aeroscapes_reimagine")
public final class EnduranceClimbingReforge {
  private EnduranceClimbingReforge() {}

  @SubscribeEvent
  public static void adjust(ClimbingGearEvent event) {
    event.multiply(multiplier(event.action(), ReforgeProfiles.basePath(event.equipment())));
  }

  public static double multiplier(ClimbingGearEvent.Action action, String profile) {
    String prefix =
        switch (action) {
          case PICK_CLIMB -> "climbing_pick_";
          case TETHER_RECOVERY -> "safety_tether_";
          case TROLLEY_BRAKE -> "zipline_trolley_";
        };
    if (!profile.startsWith(prefix)) return 1;
    int bonus =
        switch (profile.substring(prefix.length())) {
          case "poor" -> -5;
          case "fine" -> 5;
          case "exceptional" -> 10;
          case "epic" -> 15;
          case "legendary" -> 20;
          default -> 0;
        };
    return (100 + (action == ClimbingGearEvent.Action.TETHER_RECOVERY ? bonus : -bonus)) / 100.0;
  }
}
