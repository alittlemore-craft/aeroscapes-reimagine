package dev.aeroscapes.mixin.sky;

import dev.aeroscapes.sky.WhalePodCalls;
import io.github.alittlemorecraft.sky_fauna.SkyWhale;
import io.github.alittlemorecraft.sky_fauna.Whales;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyWhale.class)
public abstract class WhaleLifecycleMixin extends FlyingMob implements WhalePodCalls.Participant {
  @Unique private final WhalePodCalls aeroscapes$podCalls = new WhalePodCalls();

  protected WhaleLifecycleMixin(EntityType<? extends FlyingMob> type, Level level) {
    super(type, level);
  }

  @Override
  public WhalePodCalls aeroscapes$podCalls() {
    return aeroscapes$podCalls;
  }

  @Inject(method = "playSound", at = @At("HEAD"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private void aeroscapes$startSong(
      SoundEvent sound, float volume, float pitch, CallbackInfo callback) {
    if (sound == Whales.AMBIENT.get()) aeroscapes$podCalls.clearAnswer();
  }

  @Override
  public void playAmbientSound() {
    super.playAmbientSound();
    if (level() instanceof ServerLevel server)
      aeroscapes$podCalls.afterAmbientCall((SkyWhale) (Object) this, server);
  }

  @Inject(method = "tick", at = @At("TAIL"))
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private void aeroscapes$answerPodCall(CallbackInfo callback) {
    if (level() instanceof ServerLevel server)
      aeroscapes$podCalls.tick((SkyWhale) (Object) this, server);
  }
}
