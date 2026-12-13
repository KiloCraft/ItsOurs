package me.drex.itsours.claim.rent;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import me.drex.itsours.util.Constants;
import me.drex.itsours.util.PlaceholderUtil;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static me.drex.itsours.util.LocalizedMessage.localized;
import static net.minecraft.network.chat.Component.literal;

public class Rent {

    public static final Codec<Rent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT.fieldOf("price").forGetter(Rent::price),
        Codec.LONG.fieldOf("period").forGetter(Rent::period),
        Codec.INT.fieldOf("max_periods").forGetter(Rent::maxPeriods),
        Codec.BOOL.optionalFieldOf("available", true).forGetter(Rent::available),
        UUIDUtil.CODEC.optionalFieldOf("tenant").forGetter(rent -> Optional.ofNullable(rent.tenant)),
        Codec.LONG.optionalFieldOf("paid_until", 0L).forGetter(Rent::paidUntil),
        UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("trusted", List.of()).forGetter(rent -> List.copyOf(rent.trusted))
    ).apply(instance, (price, period, maxPeriods, available, tenant, paidUntil, trusted) -> new Rent(price, period, maxPeriods, available, tenant.orElse(null), paidUntil, new HashSet<>(trusted))));

    private int price;
    private long period;
    private int maxPeriods;
    private boolean available;
    @Nullable
    private UUID tenant;
    private long paidUntil;
    // Players trusted by the tenant, cleared when the lease ends
    private final Set<UUID> trusted;

    public Rent(int price, long period, int maxPeriods, boolean available, @Nullable UUID tenant, long paidUntil, Set<UUID> trusted) {
        this.price = price;
        this.period = period;
        this.maxPeriods = maxPeriods;
        this.available = available;
        this.tenant = tenant;
        this.paidUntil = paidUntil;
        this.trusted = trusted;
    }

    public Rent(int price, long period, int maxPeriods) {
        this(price, period, maxPeriods, true, null, 0, new HashSet<>());
    }

    public int price() {
        return price;
    }

    public long period() {
        return period;
    }

    public int maxPeriods() {
        return maxPeriods;
    }

    public boolean available() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public long paidUntil() {
        return paidUntil;
    }

    // The tenant is only returned while the rent is paid
    public Optional<UUID> tenant() {
        return isRented() ? Optional.ofNullable(tenant) : Optional.empty();
    }

    public boolean isTenant(UUID uuid) {
        return tenant().filter(uuid::equals).isPresent();
    }

    public boolean isMember(UUID uuid) {
        return isTenant(uuid) || (isRented() && trusted.contains(uuid));
    }

    public Set<UUID> trusted() {
        return trusted;
    }

    public boolean isRented() {
        return tenant != null && remaining() > 0;
    }

    public boolean isExpired() {
        return tenant != null && remaining() <= 0;
    }

    @Nullable
    public UUID lastTenant() {
        return tenant;
    }

    public long remaining() {
        return Math.max(0, paidUntil - System.currentTimeMillis());
    }

    public int payablePeriods() {
        return (int) Math.max(0, (maxPeriods * period - remaining()) / period);
    }

    public void start(UUID tenant) {
        this.tenant = tenant;
        this.paidUntil = System.currentTimeMillis();
    }

    public void extend(int periods) {
        this.paidUntil += periods * period;
    }

    public void setTerms(int price, long period, int maxPeriods) {
        this.price = price;
        this.period = period;
        this.maxPeriods = maxPeriods;
    }

    public void addTime(long millis) {
        this.paidUntil += millis;
    }

    public void end() {
        this.tenant = null;
        this.paidUntil = 0;
        this.trusted.clear();
    }

    public static Component formatPrice(int amount) {
        return literal(amount + "x ").append(Constants.RENT_ITEM.getDefaultInstance().getHoverName());
    }

    public Map<String, Component> placeholders(MinecraftServer server) {
        return PlaceholderUtil.mergePlaceholderMaps(
            Map.of(
                "rent_price", formatPrice(price),
                "rent_period", formatDuration(period),
                "rent_max_periods", literal(String.valueOf(maxPeriods)),
                "rent_remaining", formatDuration(remaining()),
                "rent_payable_periods", literal(String.valueOf(payablePeriods())),
                "rent_trusted", PlaceholderUtil.list(trusted, uuid -> PlaceholderUtil.uuid("trusted_", uuid, server), "text.itsours.placeholders.trusted")
            ),
            tenant().map(uuid -> PlaceholderUtil.uuid("rent_tenant_", uuid, server))
                .orElse(Map.of("rent_tenant_name", localized("text.itsours.rent.noTenant"), "rent_tenant_uuid", literal("")))
        );
    }

    public static Component formatDuration(long millis) {
        long days = TimeUnit.MILLISECONDS.toDays(millis);
        long hours = TimeUnit.MILLISECONDS.toHours(millis) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60;
        List<String> parts = new ArrayList<>();
        if (days > 0) parts.add(days + "d");
        if (hours > 0) parts.add(hours + "h");
        if (minutes > 0 || parts.isEmpty()) parts.add(minutes + "m");
        return literal(String.join(" ", parts));
    }

}
