package me.drex.itsours.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import me.drex.itsours.claim.AbstractClaim;
import me.drex.itsours.claim.flags.Flags;
import me.drex.itsours.claim.flags.node.Node;
import me.drex.itsours.claim.list.ClaimList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BrittleIceBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

import static me.drex.itsours.util.LocalizedMessage.localized;
import static me.drex.itsours.util.LocalizedMessage.sendMessage;

@Mixin(BrittleIceBlock.class)
public abstract class BrittleIceBlockMixin {

    @ModifyReturnValue(
        method = "shouldEntityIncreaseCracking",
        at = @At("RETURN")
    )
    private boolean itsours$canPlayerCrackIce(boolean original, Entity entity, BlockPos pos, ServerLevel level) {
        if (!original || !(entity instanceof Player player)) return original;
        Optional<AbstractClaim> claim = ClaimList.getClaimAt(level, pos);
        if (claim.isPresent() && !claim.get().checkAction(player.getUUID(), Flags.MINE, Node.registry(BuiltInRegistries.BLOCK, (BrittleIceBlock) (Object) this))) {
            sendMessage(player, localized("text.itsours.action.disallowed.break_block", player), true);
            return false;
        }
        return true;
    }

}
