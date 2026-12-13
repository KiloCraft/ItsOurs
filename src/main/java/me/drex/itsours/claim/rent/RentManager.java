package me.drex.itsours.claim.rent;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import me.drex.itsours.claim.AbstractClaim;
import me.drex.itsours.claim.Subzone;
import me.drex.itsours.claim.list.ClaimList;
import me.drex.itsours.data.DataManager;
import me.drex.itsours.user.PlayerData;
import me.drex.itsours.util.Constants;
import me.drex.itsours.util.PlaceholderUtil;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static me.drex.itsours.util.LocalizedMessage.localized;
import static net.minecraft.network.chat.Component.literal;

public class RentManager {

    public static final DynamicCommandExceptionType NOT_RENTABLE = new DynamicCommandExceptionType(source -> localized("text.itsours.rent.notRentable", (CommandSourceStack) source));
    public static final DynamicCommandExceptionType ALREADY_RENTED = new DynamicCommandExceptionType(source -> localized("text.itsours.rent.alreadyRented", (CommandSourceStack) source));
    public static final DynamicCommandExceptionType OWN_CLAIM = new DynamicCommandExceptionType(source -> localized("text.itsours.rent.ownClaim", (CommandSourceStack) source));
    public static final Dynamic2CommandExceptionType NOT_ENOUGH_ITEMS = new Dynamic2CommandExceptionType((source, total) -> localized("text.itsours.rent.notEnoughItems", Map.of("total", Rent.formatPrice((Integer) total)), (CommandSourceStack) source));
    public static final Dynamic2CommandExceptionType MAX_PERIODS = new Dynamic2CommandExceptionType((source, periods) -> localized("text.itsours.rent.maxPeriods", Map.of("periods", literal(periods.toString())), (CommandSourceStack) source));

    private static final int CHECK_INTERVAL = 20 * 60;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(RentManager::tick);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK_INTERVAL != 0) return;
        List<Subzone> expired = new ArrayList<>();
        for (AbstractClaim claim : ClaimList.getClaims()) {
            if (claim instanceof Subzone subzone && subzone.getRent() != null && subzone.getRent().isExpired()) {
                expired.add(subzone);
            }
        }
        for (Subzone subzone : expired) {
            ServerPlayer tenant = server.getPlayerList().getPlayer(subzone.getRent().lastTenant());
            if (tenant != null) {
                tenant.sendSystemMessage(localized("text.itsours.rent.expired", subzone.placeholders(server), tenant));
            }
            endLease(subzone);
        }
    }

    public static void endLease(Subzone subzone) {
        Rent rent = subzone.getRent();
        if (rent == null) return;
        rent.end();
        if (!rent.available()) subzone.setRent(null);
    }

    public static boolean hasActiveRent(AbstractClaim claim) {
        if (claim instanceof Subzone subzone && subzone.getRent() != null && subzone.getRent().isRented()) return true;
        for (Subzone subzone : claim.getSubzones()) {
            if (hasActiveRent(subzone)) return true;
        }
        return false;
    }

    public static Rent getRent(CommandSourceStack src, AbstractClaim claim) throws CommandSyntaxException {
        if (claim instanceof Subzone subzone && subzone.getRent() != null) return subzone.getRent();
        throw NOT_RENTABLE.create(src);
    }

    public static int pay(CommandSourceStack src, Subzone subzone, int periods) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        MinecraftServer server = src.getServer();
        Rent rent = getRent(src, subzone);
        if (rent.isExpired()) endLease(subzone);
        UUID uuid = player.getUUID();
        if (subzone.getOwner().equals(uuid)) throw OWN_CLAIM.create(src);
        if (!rent.available()) throw NOT_RENTABLE.create(src);
        if (rent.isRented() && !rent.isTenant(uuid)) throw ALREADY_RENTED.create(src);
        if (periods > rent.payablePeriods()) throw MAX_PERIODS.create(src, rent.payablePeriods());

        int total = Math.multiplyExact(rent.price(), periods);
        if (!removeItems(player.getInventory(), total)) throw NOT_ENOUGH_ITEMS.create(src, total);
        PlayerData ownerData = DataManager.updateUserData(subzone.getOwner());
        ownerData.setRentEarnings(ownerData.rentEarnings() + total);

        if (!rent.isRented()) rent.start(uuid);
        rent.extend(periods);
        ServerPlayer owner = server.getPlayerList().getPlayer(subzone.getOwner());
        if (owner != null) {
            owner.sendSystemMessage(localized("text.itsours.rent.received", placeholders(server, subzone, periods, total, PlaceholderUtil.gameProfile("tenant_", player.nameAndId())), owner));
        }
        return total;
    }

    private static boolean removeItems(Inventory inventory, int amount) {
        int count = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (isRentItem(stack)) count += stack.getCount();
        }
        if (count < amount) return false;
        int remaining = amount;
        for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!isRentItem(stack)) continue;
            int removed = Math.min(remaining, stack.getCount());
            stack.shrink(removed);
            remaining -= removed;
        }
        inventory.setChanged();
        return true;
    }

    // Plain items only, so renamed items aren't eaten by accident
    private static boolean isRentItem(ItemStack stack) {
        return stack.is(Constants.RENT_ITEM) && stack.getComponentsPatch().isEmpty();
    }

    public static int collect(ServerPlayer player) {
        PlayerData data = DataManager.updateUserData(player.getUUID());
        int amount = data.rentEarnings();
        data.setRentEarnings(0);
        int remaining = amount;
        while (remaining > 0) {
            int count = Math.min(remaining, Constants.RENT_ITEM.getDefaultMaxStackSize());
            player.getInventory().placeItemBackInInventory(new ItemStack(Constants.RENT_ITEM, count), Prediction.SERVER_ONLY);
            remaining -= count;
        }
        return amount;
    }

    @SafeVarargs
    public static Map<String, Component> placeholders(MinecraftServer server, Subzone subzone, int periods, int total, Map<String, Component>... extra) {
        Rent rent = subzone.getRent();
        return PlaceholderUtil.mergePlaceholderMaps(
            subzone.placeholders(server),
            rent != null ? rent.placeholders(server) : Map.of(),
            Map.of(
                "periods", literal(String.valueOf(periods)),
                "total", Rent.formatPrice(total)
            ),
            PlaceholderUtil.mergePlaceholderMaps(extra)
        );
    }

}
