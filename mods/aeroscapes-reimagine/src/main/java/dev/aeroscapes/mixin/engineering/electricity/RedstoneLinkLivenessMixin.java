package dev.aeroscapes.mixin.engineering.electricity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LinkBehaviour.class, remap = false)
abstract class RedstoneLinkLivenessMixin {
  @WrapOperation(
      method = "isAlive()Z",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"),
      require = 1,
      allow = 1)
  @SuppressWarnings("PMD.UnusedPrivateMethod")
  private BlockEntity aeroscapes$residentLink(
      Level level, BlockPos pos, Operation<BlockEntity> original) {
    if (!(level instanceof ServerLevel server)) return original.call(level, pos);
    // During unload, isLoaded can still be true while a full chunk request waits on this callback.
    var chunk =
        server
            .getChunkSource()
            .getChunkNow(
                SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()));
    return chunk == null ? null : chunk.getBlockEntities().get(pos);
  }
}
