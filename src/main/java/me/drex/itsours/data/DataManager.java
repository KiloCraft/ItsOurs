package me.drex.itsours.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import me.drex.itsours.claim.Claim;
import me.drex.itsours.claim.flags.Flag;
import me.drex.itsours.claim.flags.Flags;
import me.drex.itsours.claim.flags.node.Node;
import me.drex.itsours.claim.flags.util.Value;
import me.drex.itsours.claim.list.ClaimList;
import me.drex.itsours.claim.flags.holder.FlagData;
import me.drex.itsours.user.PlayerData;
import me.drex.itsours.util.Constants;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.Items;
import net.minecraft.nbt.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

import static me.drex.itsours.ItsOurs.LOGGER;
import static me.drex.itsours.data.ItsOursSchemas.FIXER;

public class DataManager {

    public static final int CURRENT_DATA_VERSION = 9;
    private static Map<UUID, PlayerData> playerData = new HashMap<>();
    private static FlagData defaultFlags = new FlagData();
    static {
        // Vanilla behaviour
        defaultFlags.set(Flag.flag(Flags.MOB_SPAWN), Value.ALLOW);
        // Allow elytra
        defaultFlags.set(Flag.flag(Flags.GLIDE), Value.ALLOW);
        defaultFlags.set(Flag.flag(Flags.USE_ITEM, Node.item(Items.FIREWORK_ROCKET)), Value.ALLOW);
        // Allow eating
        defaultFlags.set(Flag.flag(Flags.USE_ITEM, Node.group(BuiltInRegistries.ITEM, ConventionalItemTags.FOODS)), Value.ALLOW);
        // Allow basic blocks
        defaultFlags.set(Flag.flag(Flags.INTERACT_BLOCK, Node.block(Blocks.CRAFTING_TABLE)), Value.ALLOW);
        defaultFlags.set(Flag.flag(Flags.INTERACT_BLOCK, Node.block(Blocks.ENDER_CHEST)), Value.ALLOW);
        // Allow claim fly
        defaultFlags.set(Flag.flag(Flags.CLAIM_FLY), Value.ALLOW);
    }
    public static final Codec<?> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        ClaimList.CODEC.fieldOf("claims").forGetter((ignored) -> ClaimList.getClaims().stream().filter(claim -> claim instanceof Claim).map(claim -> (Claim) claim).toList()),
        FlagData.CODEC.fieldOf("default_flags").forGetter(ignored -> DataManager.defaultSettings()),
        Codec.unboundedMap(UUIDUtil.STRING_CODEC, PlayerData.CODEC).fieldOf("players").forGetter(ignored -> DataManager.playerData())
    ).apply(instance, (claims, defaultFlags, playerData) -> {
        init(claims, defaultFlags, playerData);
        return null;
    }));

    public static final Set<String> unknownFlags = new HashSet<>();
    private static boolean loadingFailed = false;
    private static boolean initialized = false;

    public static void init(List<Claim> claims, FlagData defaultFlags, Map<UUID, PlayerData> players) {
        ClaimList.load(claims);
        playerData = new HashMap<>(players);
        DataManager.defaultFlags = defaultFlags;
    }

    public static PlayerData getUserData(UUID uuid) {
        return playerData.getOrDefault(uuid, new PlayerData(false, false, false, Constants.DEFAULT_CLAIM_BLOCKS, 0));
    }

    public static PlayerData updateUserData(UUID uuid) {
        return playerData.computeIfAbsent(uuid, ignored -> new PlayerData(false, false, false, Constants.DEFAULT_CLAIM_BLOCKS, 0));
    }

    public static void load(MinecraftServer server) {
        Path data = server.getWorldPath(LevelResource.DATA).resolve("itsours").resolve("claims.dat");
        if (Files.notExists(data)) {
            LOGGER.debug("Claim data file not found.");
            initialized = true;
        } else {
            try {
                LOGGER.info("Loading claim data {}kB", Files.size(data) / 1024);
                Dynamic<Tag> dynamic = new Dynamic<>(NbtOps.INSTANCE, NbtIo.readCompressed(data, NbtAccounter.unlimitedHeap()));
                int dataVersion = dynamic.get("dataVersion").asInt(CURRENT_DATA_VERSION);
                dynamic.remove("dataVersion");
                dynamic = FIXER.update(ItsOursTypeReferences.ROOT, dynamic, dataVersion, CURRENT_DATA_VERSION);
                Tag element = dynamic.getValue();
                initialized = true;
                DataResult<?> dataResult = CODEC.parse(NbtOps.INSTANCE, element);
                dataResult.getOrThrow(error -> new IllegalStateException("Failed to parse claim data: '" + error + "'"));
                if (unknownFlags.isEmpty()) {
                    LOGGER.info("Claim data loaded successfully");
                } else {
                    LOGGER.warn("Claim data loaded successfully, with {} unknown flags:", unknownFlags.size());
                    for (String unknownFlag : unknownFlags) {
                        LOGGER.warn(unknownFlag);
                    }
                }
            } catch (IOException e) {
                LOGGER.error("Failed to load claim data {}", data, e);
                loadingFailed = true;
            }
        }
    }

    public static void save(MinecraftServer server) {
        if (loadingFailed || !initialized) return;
        DataResult<Tag> dataResult = CODEC.encodeStart(NbtOps.INSTANCE, null);
        Tag nbtElement = dataResult.resultOrPartial(error -> LOGGER.error("Failed to encode claim data: '{}'", error)).orElseThrow();
        Path basePath = server.getWorldPath(LevelResource.DATA).resolve("itsours");
        Path data = basePath.resolve("claims.dat");
        Path backup = basePath.resolve("claims.dat_old");
        if (!(nbtElement instanceof CompoundTag root)) {
            return;
        }
        root.putInt("dataVersion", CURRENT_DATA_VERSION);
        if (Files.exists(data)) {
            try {
                LOGGER.debug("Creating backup of: {} ({}kb)", data, Files.size(data) / 1024);
                Files.move(data, backup, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LOGGER.error("Failed to create backup of {} at {}", data, backup, e);
            }
        }
        try {
            Files.createDirectories(basePath);
            NbtIo.writeCompressed(root, Files.newOutputStream(data));
        } catch (IOException e) {
            LOGGER.error("Failed to save claim data {}", data, e);
        }
    }

    public static FlagData defaultSettings() {
        return defaultFlags;
    }

    public static Map<UUID, PlayerData> playerData() {
        return playerData;
    }
}
