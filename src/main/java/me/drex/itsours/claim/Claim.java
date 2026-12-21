package me.drex.itsours.claim;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import me.drex.itsours.claim.flags.Flag;
import me.drex.itsours.claim.flags.context.DefaultContext;
import me.drex.itsours.claim.flags.holder.FlagData;
import me.drex.itsours.claim.groups.ClaimGroupManager;
import me.drex.itsours.claim.list.ClaimList;
import me.drex.itsours.claim.flags.visitor.FlagVisitor;
import me.drex.itsours.claim.util.ClaimMessages;
import me.drex.itsours.data.DataManager;
import me.drex.itsours.user.ClaimTrackingPlayer;
import me.drex.itsours.util.ClaimBox;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class Claim extends AbstractClaim {

    public static final Codec<Claim> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("name").forGetter(AbstractClaim::getName),
        UUIDUtil.CODEC.fieldOf("owner").forGetter(AbstractClaim::getOwner),
        ClaimBox.CODEC.fieldOf("box").forGetter(AbstractClaim::getBox),
        Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(AbstractClaim::getDimension),
        Codec.list(Subzone.CODEC).fieldOf("subzones").forGetter(AbstractClaim::getSubzones),
        FlagData.CODEC.fieldOf("flags").forGetter(AbstractClaim::getFlags),
        Codec.unboundedMap(UUIDUtil.STRING_CODEC, FlagData.CODEC).fieldOf("player_flags").forGetter(AbstractClaim::getPlayerFlags),
        ClaimGroupManager.CODEC.fieldOf("groups").forGetter(AbstractClaim::getGroupManager),
        ClaimMessages.CODEC.fieldOf("messages").forGetter(AbstractClaim::getMessages)
    ).apply(instance, (name, owner, box, dimension, subzones, flags, playerFlags, groups, claimMessages) -> {
        Claim claim = new Claim(name, owner, box, dimension, subzones, flags, playerFlags, groups, claimMessages);
        subzones.forEach(subzone -> subzone.setParent(claim));
        return claim;
    }));

    private UUID owner;

    public Claim(String name, UUID owner, ClaimBox box, ResourceKey<Level> dimension, List<Subzone> subzones, FlagData flags, Map<UUID, FlagData> playerFlags, ClaimGroupManager groups, ClaimMessages messages) {
        super(name, box, dimension, new ArrayList<>(subzones), flags, new HashMap<>(playerFlags), groups, messages);
        this.owner = owner;
    }

    public Claim(String name, UUID owner, ClaimBox box, Level world) {
        super(name, box, world);
        this.owner = owner;
    }

    @Override
    public boolean canRename(String newName) {
        if (ClaimList.getClaim(newName).isEmpty()) {
            return super.canRename(newName);
        }
        return false;
    }

    @Override
    public String getFullName() {
        return getName();
    }

    @Override
    public Claim getMainClaim() {
        return this;
    }

    @Override
    public UUID getOwner() {
        return this.owner;
    }

    public void setOwner(UUID owner) {
        ClaimList.removeClaim(this);
        this.owner = owner;
        ClaimList.addClaim(this);
    }

    @Override
    public void visit(@Nullable UUID uuid, Flag flag, FlagVisitor visitor) {
        DataManager.defaultSettings().visit(this, flag, DefaultContext.INSTANCE, visitor);
        super.visit(uuid, flag, visitor);
    }

    @Override
    public int getDepth() {
        return 0;
    }

}
