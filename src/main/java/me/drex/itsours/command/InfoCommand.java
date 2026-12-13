package me.drex.itsours.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import me.drex.itsours.claim.AbstractClaim;
import me.drex.itsours.claim.Subzone;
import me.drex.itsours.claim.list.ClaimList;
import me.drex.itsours.claim.rent.Rent;
import me.drex.itsours.claim.rent.RentManager;
import me.drex.itsours.command.argument.ClaimArgument;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Map;

import static me.drex.itsours.util.LocalizedMessage.localized;

public class InfoCommand extends AbstractCommand {

    public static final InfoCommand INSTANCE = new InfoCommand();

    private InfoCommand() {
        super("info");
    }

    @Override
    protected void register(LiteralArgumentBuilder<CommandSourceStack> literal) {
        literal.then(
                ClaimArgument.ownClaims()
                    .executes(ctx -> executeInfo(ctx.getSource(), ClaimArgument.getClaim(ctx)))
            )
            .executes(ctx -> executeInfo(ctx.getSource(), getClaim(ctx.getSource())));
    }

    private int executeInfo(CommandSourceStack src, AbstractClaim claim) {
        MutableComponent info = localized("text.itsours.commands.info", claim.placeholders(src.getServer()));
        if (claim instanceof Subzone subzone && subzone.getRent() != null) {
            Rent rent = subzone.getRent();
            Map<String, Component> placeholders = RentManager.placeholders(src.getServer(), subzone, 0, 0);
            info.append(localized("text.itsours.commands.info.rent", placeholders));
            if (rent.available()) info.append(localized("text.itsours.commands.info.rent.pay", placeholders));
            if (rent.isRented()) {
                info.append(localized("text.itsours.commands.info.rent.tenant", placeholders));
                if (!rent.trusted().isEmpty()) info.append(localized("text.itsours.commands.info.rent.trusted", placeholders));
            }
        }
        src.sendSuccess(() -> info, false);
        return 1;
    }

}
