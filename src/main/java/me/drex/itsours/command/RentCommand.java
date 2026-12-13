package me.drex.itsours.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import me.drex.itsours.ItsOurs;
import me.drex.itsours.claim.AbstractClaim;
import me.drex.itsours.claim.Subzone;
import me.drex.itsours.claim.list.ClaimList;
import me.drex.itsours.claim.rent.Rent;
import me.drex.itsours.claim.rent.RentManager;
import me.drex.itsours.command.argument.ClaimArgument;
import me.drex.itsours.data.DataManager;
import me.drex.itsours.user.PlayerData;
import me.drex.itsours.util.PlaceholderUtil;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.players.NameAndId;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static me.drex.itsours.util.LocalizedMessage.localized;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public class RentCommand extends AbstractCommand {

    public static final RentCommand INSTANCE = new RentCommand();

    public static final DynamicCommandExceptionType NOT_SUBZONE = new DynamicCommandExceptionType(source -> localized("text.itsours.rent.notSubzone", (CommandSourceStack) source));
    public static final DynamicCommandExceptionType CURRENTLY_RENTED = new DynamicCommandExceptionType(source -> localized("text.itsours.rent.currentlyRented", (CommandSourceStack) source));
    public static final DynamicCommandExceptionType NOT_TENANT = new DynamicCommandExceptionType(source -> localized("text.itsours.rent.notTenant", (CommandSourceStack) source));
    public static final DynamicCommandExceptionType NOT_RENTED = new DynamicCommandExceptionType(source -> localized("text.itsours.rent.notRented", (CommandSourceStack) source));
    public static final DynamicCommandExceptionType NOTHING_TO_COLLECT = new DynamicCommandExceptionType(source -> localized("text.itsours.rent.nothingToCollect", (CommandSourceStack) source));

    private static final SuggestionProvider<CommandSourceStack> RENTABLE_CLAIMS_PROVIDER = SuggestionProviders.serverOnly((server, context, builder) ->
        SuggestionContext.suggest(ClaimList.getClaims().stream().filter(claim -> claim instanceof Subzone subzone && subzone.getRent() != null).map(AbstractClaim::getFullName), builder));

    private RentCommand() {
        super("rent");
    }

    @Override
    protected void register(LiteralArgumentBuilder<CommandSourceStack> literal) {
        literal.then(
            literal("offer").then(
                ClaimArgument.ownClaims().then(
                    argument("price", IntegerArgument.integer(1, 64 * 36)).then(
                        argument("days", IntegerArgument.integer(1, 365)).then(
                            argument("max_periods", IntegerArgument.integer(1, 100))
                                .executes(ctx -> executeOffer(ctx.getSource(), ClaimArgument.getClaim(ctx), IntegerArgument.getInteger(ctx, "price"), IntegerArgument.getInteger(ctx, "days"), IntegerArgument.getInteger(ctx, "max_periods")))
                        ).executes(ctx -> executeOffer(ctx.getSource(), ClaimArgument.getClaim(ctx), IntegerArgument.getInteger(ctx, "price"), IntegerArgument.getInteger(ctx, "days"), 1))
                    )
                )
            )
        ).then(
            literal("cancel").then(
                ClaimArgument.ownClaims()
                    .executes(ctx -> executeCancel(ctx.getSource(), ClaimArgument.getClaim(ctx)))
            )
        ).then(
            literal("pay").then(
                rentableClaim().then(
                    argument("periods", IntegerArgument.integer(1, 100))
                        .executes(ctx -> executePay(ctx.getSource(), ClaimArgument.getClaim(ctx), IntegerArgument.getInteger(ctx, "periods")))
                ).executes(ctx -> executePay(ctx.getSource(), ClaimArgument.getClaim(ctx), 1))
            ).executes(ctx -> executePay(ctx.getSource(), getClaim(ctx.getSource()), 1))
        ).then(
            literal("leave").then(
                rentableClaim().then(
                    literal("confirm")
                        .executes(ctx -> executeLeave(ctx.getSource(), ClaimArgument.getClaim(ctx), true))
                ).executes(ctx -> executeLeave(ctx.getSource(), ClaimArgument.getClaim(ctx), false))
            ).executes(ctx -> executeLeave(ctx.getSource(), getClaim(ctx.getSource()), false))
        ).then(
            literal("trust").then(
                rentableClaim().then(
                    argument("targets", GameProfileArgument.gameProfile())
                        .executes(ctx -> executeTrust(ctx.getSource(), ClaimArgument.getClaim(ctx), GameProfileArgument.getGameProfiles(ctx, "targets"), true))
                )
            )
        ).then(
            literal("distrust").then(
                rentableClaim().then(
                    argument("targets", GameProfileArgument.gameProfile())
                        .executes(ctx -> executeTrust(ctx.getSource(), ClaimArgument.getClaim(ctx), GameProfileArgument.getGameProfiles(ctx, "targets"), false))
                )
            )
        ).then(
            literal("list")
                .executes(ctx -> executeList(ctx.getSource()))
        ).then(
            literal("collect")
                .executes(ctx -> executeCollect(ctx.getSource()))
        ).then(
            Commands.literal("admin").requires(PermissionPredicates.require(ItsOurs.id("rent/admin"), PermissionLevel.GAMEMASTERS))
                .then(
                    Commands.literal("terms").then(
                        rentableClaim().then(
                            Commands.argument("price", IntegerArgument.integer(1, 64 * 36)).then(
                                Commands.argument("days", IntegerArgument.integer(1, 365)).then(
                                    Commands.argument("max_periods", IntegerArgument.integer(1, 100))
                                        .executes(ctx1 -> executeTerms(ctx1.getSource(), ClaimArgument.getClaim(ctx1), IntegerArgument.getInteger(ctx1, "price"), IntegerArgument.getInteger(ctx1, "days"), IntegerArgument.getInteger(ctx1, "max_periods")))
                                )
                            )
                        )
                    )
                ).then(
                    Commands.literal("tenant").then(
                        rentableClaim().then(
                            Commands.argument("target", GameProfileArgument.gameProfile()).then(
                                Commands.argument("days", IntegerArgument.integer(1, 365))
                                    .executes(ctx1 -> executeSetTenant(ctx1.getSource(), ClaimArgument.getClaim(ctx1), GameProfileArgument.getGameProfiles(ctx1, "target"), IntegerArgument.getInteger(ctx1, "days")))
                            )
                        )
                    )
                ).then(
                    Commands.literal("time").then(
                        rentableClaim().then(
                            Commands.argument("hours", IntegerArgument.integer(-24 * 365, 24 * 365))
                                .executes(ctx1 -> executeTime(ctx1.getSource(), ClaimArgument.getClaim(ctx1), IntegerArgument.getInteger(ctx1, "hours")))
                        )
                    )
                ).then(
                    Commands.literal("evict").then(
                        rentableClaim()
                            .executes(ctx1 -> executeEvict(ctx1.getSource(), ClaimArgument.getClaim(ctx1)))
                    )
                ).then(
                    Commands.literal("remove").then(
                        rentableClaim()
                            .executes(ctx1 -> executeRemove(ctx1.getSource(), ClaimArgument.getClaim(ctx1)))
                    )
                ).then(
                    Commands.literal("earnings").then(
                        Commands.argument("target", GameProfileArgument.gameProfile())
                            .then(
                                Commands.literal("set").then(
                                    Commands.argument("amount", IntegerArgument.integer(0))
                                        .executes(ctx1 -> executeEarnings(ctx1.getSource(), GameProfileArgument.getGameProfiles(ctx1, "target"), IntegerArgument.getInteger(ctx1, "amount")))
                                )
                            )
                            .executes(ctx1 -> executeEarnings(ctx1.getSource(), GameProfileArgument.getGameProfiles(ctx1, "target"), -1))
                    )
                )
        );
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> rentableClaim() {
        return argument("claim", StringArgument.word()).suggests(RENTABLE_CLAIMS_PROVIDER);
    }

    private void validateOwner(CommandSourceStack src, AbstractClaim claim) throws CommandSyntaxException {
        if (!claim.getOwner().equals(src.getEntityOrException().getUUID()) && !src.checkPermission(ItsOurs.id("rent/manage"), PermissionLevel.GAMEMASTERS)) {
            throw MISSING_PERMISSION.create(src);
        }
    }

    private int executeOffer(CommandSourceStack src, AbstractClaim claim, int price, int days, int maxPeriods) throws CommandSyntaxException {
        if (!(claim instanceof Subzone subzone)) throw NOT_SUBZONE.create(src);
        validateOwner(src, claim);
        if (subzone.getRent() != null && subzone.getRent().isRented()) throw CURRENTLY_RENTED.create(src);
        subzone.setRent(new Rent(price, TimeUnit.DAYS.toMillis(days), maxPeriods));
        src.sendSuccess(() -> localized("text.itsours.commands.rent.offer", RentManager.placeholders(src.getServer(), subzone, 0, 0), src), false);
        return 1;
    }

    private int executeCancel(CommandSourceStack src, AbstractClaim claim) throws CommandSyntaxException {
        Rent rent = RentManager.getRent(src, claim);
        validateOwner(src, claim);
        Subzone subzone = (Subzone) claim;
        if (rent.isRented()) {
            // The current tenant keeps the claim until the paid time runs out
            rent.setAvailable(false);
            src.sendSuccess(() -> localized("text.itsours.commands.rent.cancel.pending", RentManager.placeholders(src.getServer(), subzone, 0, 0), src), false);
        } else {
            subzone.setRent(null);
            src.sendSuccess(() -> localized("text.itsours.commands.rent.cancel", claim.placeholders(src.getServer()), src), false);
        }
        return 1;
    }

    private int executePay(CommandSourceStack src, AbstractClaim claim, int periods) throws CommandSyntaxException {
        if (!(claim instanceof Subzone subzone)) throw NOT_SUBZONE.create(src);
        int total = RentManager.pay(src, subzone, periods);
        src.sendSuccess(() -> localized("text.itsours.commands.rent.pay", RentManager.placeholders(src.getServer(), subzone, periods, total), src), false);
        return 1;
    }

    private int executeLeave(CommandSourceStack src, AbstractClaim claim, boolean confirmed) throws CommandSyntaxException {
        Rent rent = RentManager.getRent(src, claim);
        UUID uuid = src.getPlayerOrException().getUUID();
        if (!rent.isTenant(uuid)) throw NOT_TENANT.create(src);
        if (!confirmed) {
            src.sendSuccess(() -> localized("text.itsours.commands.rent.leave.confirm", PlaceholderUtil.mergePlaceholderMaps(claim.placeholders(src.getServer()), rent.placeholders(src.getServer())), src), false);
            return 1;
        }
        RentManager.endLease((Subzone) claim);
        src.sendSuccess(() -> localized("text.itsours.commands.rent.leave", claim.placeholders(src.getServer()), src), false);
        return 1;
    }

    private int executeTrust(CommandSourceStack src, AbstractClaim claim, Collection<NameAndId> targets, boolean trust) throws CommandSyntaxException {
        Rent rent = RentManager.getRent(src, claim);
        if (!rent.isTenant(src.getPlayerOrException().getUUID()) && !src.checkPermission(ItsOurs.id("rent/manage"), PermissionLevel.GAMEMASTERS)) throw NOT_TENANT.create(src);
        int result = 0;
        for (NameAndId target : targets) {
            Map<String, Component> placeholders = PlaceholderUtil.mergePlaceholderMaps(PlaceholderUtil.gameProfile("target_", target), claim.placeholders(src.getServer()));
            boolean changed = trust ? rent.trusted().add(target.id()) : rent.trusted().remove(target.id());
            if (changed) {
                src.sendSuccess(() -> localized(trust ? "text.itsours.commands.rent.trust" : "text.itsours.commands.rent.distrust", placeholders), false);
                result++;
            } else {
                src.sendFailure(localized(trust ? "text.itsours.commands.trust.nothingChanged" : "text.itsours.commands.distrust.nothingChanged", placeholders));
            }
        }
        return result;
    }

    private int executeList(CommandSourceStack src) {
        List<Subzone> rentable = ClaimList.getClaims().stream()
            .filter(claim -> claim instanceof Subzone subzone && subzone.getRent() != null)
            .map(claim -> (Subzone) claim)
            .toList();
        if (rentable.isEmpty()) {
            src.sendFailure(localized("text.itsours.commands.rent.list.empty", src));
            return 0;
        }
        src.sendSuccess(() -> localized("text.itsours.commands.rent.list", Map.of("count", Component.literal(String.valueOf(rentable.size()))), src), false);
        for (Subzone subzone : rentable) {
            String key = subzone.getRent().isRented() ? "text.itsours.commands.rent.list.rented" : "text.itsours.commands.rent.list.available";
            src.sendSuccess(() -> localized(key, RentManager.placeholders(src.getServer(), subzone, 0, 0), src), false);
        }
        return rentable.size();
    }

    private int executeTerms(CommandSourceStack src, AbstractClaim claim, int price, int days, int maxPeriods) throws CommandSyntaxException {
        Rent rent = RentManager.getRent(src, claim);
        rent.setTerms(price, TimeUnit.DAYS.toMillis(days), maxPeriods);
        src.sendSuccess(() -> localized("text.itsours.commands.rent.admin.terms", RentManager.placeholders(src.getServer(), (Subzone) claim, 0, 0), src), false);
        return 1;
    }

    private int executeSetTenant(CommandSourceStack src, AbstractClaim claim, Collection<NameAndId> targets, int days) throws CommandSyntaxException {
        Rent rent = RentManager.getRent(src, claim);
        if (targets.isEmpty()) throw EntityArgument.NO_PLAYERS_FOUND.create();
        if (targets.size() > 1) throw EntityArgument.ERROR_NOT_SINGLE_PLAYER.create();
        NameAndId target = targets.iterator().next();
        rent.end();
        rent.start(target.id());
        rent.addTime(TimeUnit.DAYS.toMillis(days));
        src.sendSuccess(() -> localized("text.itsours.commands.rent.admin.tenant", RentManager.placeholders(src.getServer(), (Subzone) claim, 0, 0), src), false);
        return 1;
    }

    private int executeTime(CommandSourceStack src, AbstractClaim claim, int hours) throws CommandSyntaxException {
        Rent rent = RentManager.getRent(src, claim);
        if (!rent.isRented()) throw NOT_RENTED.create(src);
        rent.addTime(TimeUnit.HOURS.toMillis(hours));
        if (!rent.isRented()) {
            RentManager.endLease((Subzone) claim);
            src.sendSuccess(() -> localized("text.itsours.commands.rent.admin.evict", claim.placeholders(src.getServer()), src), false);
        } else {
            src.sendSuccess(() -> localized("text.itsours.commands.rent.admin.time", RentManager.placeholders(src.getServer(), (Subzone) claim, 0, 0), src), false);
        }
        return 1;
    }

    private int executeEvict(CommandSourceStack src, AbstractClaim claim) throws CommandSyntaxException {
        Rent rent = RentManager.getRent(src, claim);
        if (!rent.isRented()) throw NOT_RENTED.create(src);
        RentManager.endLease((Subzone) claim);
        src.sendSuccess(() -> localized("text.itsours.commands.rent.admin.evict", claim.placeholders(src.getServer()), src), false);
        return 1;
    }

    private int executeRemove(CommandSourceStack src, AbstractClaim claim) throws CommandSyntaxException {
        RentManager.getRent(src, claim);
        ((Subzone) claim).setRent(null);
        src.sendSuccess(() -> localized("text.itsours.commands.rent.admin.remove", claim.placeholders(src.getServer()), src), false);
        return 1;
    }

    private int executeEarnings(CommandSourceStack src, Collection<NameAndId> targets, int amount) throws CommandSyntaxException {
        if (targets.isEmpty()) throw EntityArgument.NO_PLAYERS_FOUND.create();
        for (NameAndId target : targets) {
            PlayerData data = DataManager.updateUserData(target.id());
            if (amount >= 0) data.setRentEarnings(amount);
            src.sendSuccess(() -> localized("text.itsours.commands.rent.admin.earnings", PlaceholderUtil.mergePlaceholderMaps(
                PlaceholderUtil.gameProfile("target_", target),
                Map.of("total", Rent.formatPrice(data.rentEarnings()))
            ), src), false);
        }
        return targets.size();
    }

    private int executeCollect(CommandSourceStack src) throws CommandSyntaxException {
        int amount = RentManager.collect(src.getPlayerOrException());
        if (amount == 0) throw NOTHING_TO_COLLECT.create(src);
        src.sendSuccess(() -> localized("text.itsours.commands.rent.collect", Map.of("total", Rent.formatPrice(amount)), src), false);
        return amount;
    }

}
