package me.drex.itsours.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import me.drex.itsours.ItsOurs;
import me.drex.itsours.claim.AbstractClaim;
import me.drex.itsours.claim.Claim;
import me.drex.itsours.claim.list.ClaimList;
import me.drex.itsours.claim.rent.RentManager;
import me.drex.itsours.claim.Subzone;
import me.drex.itsours.command.argument.ClaimArgument;
import me.drex.itsours.data.DataManager;
import me.drex.itsours.user.ClaimTrackingPlayer;
import me.drex.itsours.user.PlayerData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;

import static me.drex.itsours.util.LocalizedMessage.localized;
import static net.minecraft.commands.Commands.literal;

public class RemoveCommand extends AbstractCommand {

    public static final RemoveCommand INSTANCE = new RemoveCommand();

    public static final DynamicCommandExceptionType RENTED = new DynamicCommandExceptionType(source -> localized("text.itsours.commands.remove.rented", (CommandSourceStack) source));

    private RemoveCommand() {
        super("remove");
    }

    public static void removeClaim(CommandSourceStack src, AbstractClaim claim) {
        // Remove claim from its parents' subzone list
        if (claim instanceof Subzone subzone) {
            subzone.getParent().removeSubzone((Subzone) claim);
        }
        if (claim instanceof Claim) {
            PlayerData userData = DataManager.updateUserData(claim.getOwner());
            userData.setBlocks(Math.max(0, userData.blocks() + claim.getArea()));
        }
        // Recursively remove all subzones
        removeSubzones(claim);
        ClaimList.removeClaim(claim);
        claim.notifyTrackingChanges(src.getServer(), false);
    }

    public static void removeSubzones(AbstractClaim claim) {
        for (Subzone subzone : claim.getSubzones()) {
            if (!subzone.getSubzones().isEmpty()) removeSubzones(subzone);
            ClaimList.removeClaim(subzone);
        }
    }

    @Override
    protected void register(LiteralArgumentBuilder<CommandSourceStack> literal) {
        literal.then(
                ClaimArgument.ownClaims()
                    .then(
                        literal("confirm")
                            .executes(ctx -> executeRemoveConfirmed(ctx.getSource(), ClaimArgument.getClaim(ctx)))
                    )
                    .executes(ctx -> executeRemove(ctx.getSource(), ClaimArgument.getClaim(ctx)))
            )
            .executes(ctx -> executeRemove(ctx.getSource(), getClaim(ctx.getSource())));
    }

    public int executeRemove(CommandSourceStack src, AbstractClaim claim) throws CommandSyntaxException {
        if (claim.getOwner().equals(src.getEntityOrException().getUUID()) || src.checkPermission(ItsOurs.id("remove"), PermissionLevel.GAMEMASTERS)) {
            if (RentManager.hasActiveRent(claim) && !src.checkPermission(ItsOurs.id("rent/manage"), PermissionLevel.GAMEMASTERS)) throw RENTED.create(src);
            src.sendSuccess(() -> localized("text.itsours.commands.remove", claim.placeholders(src.getServer())), false);
            return 1;
        } else {
            throw MISSING_PERMISSION.create(src);
        }
    }

    public int executeRemoveConfirmed(CommandSourceStack src, AbstractClaim claim) throws CommandSyntaxException {
        if (claim.getOwner().equals(src.getEntityOrException().getUUID()) || src.checkPermission(ItsOurs.id("remove"), PermissionLevel.GAMEMASTERS)) {
            if (RentManager.hasActiveRent(claim) && !src.checkPermission(ItsOurs.id("rent/manage"), PermissionLevel.GAMEMASTERS)) throw RENTED.create(src);
            removeClaim(src, claim);
            src.sendSuccess(() -> localized("text.itsours.commands.remove.success", claim.placeholders(src.getServer())), false);
            return 1;
        } else {
            throw MISSING_PERMISSION.create(src);
        }
    }

}
