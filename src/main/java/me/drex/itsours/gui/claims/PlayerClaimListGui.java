package me.drex.itsours.gui.claims;

import eu.pb4.sgui.api.elements.GuiElementBuilder;
import me.drex.itsours.ItsOurs;
import me.drex.itsours.claim.Claim;
import me.drex.itsours.claim.list.ClaimList;
import me.drex.itsours.claim.flags.Flag;
import me.drex.itsours.gui.GuiContext;
import me.drex.itsours.gui.flags.DefaultFlagsGui;
import me.drex.itsours.util.PlaceholderUtil;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.item.Items;

import java.util.Collection;
import java.util.UUID;


public class PlayerClaimListGui extends ClaimListGui<Claim> {
    private final UUID uuid;

    public PlayerClaimListGui(GuiContext context, UUID uuid, boolean advanced) {
        super(context, advanced);
        this.uuid = uuid;
        setTitle(message("text.itsours.gui.claimlist.player.title", PlaceholderUtil.uuid("player_", uuid, context.server())));
    }

    @Override
    public Collection<Claim> elements() {
        return ClaimList.getClaimsFrom(uuid);
    }

    @Override
    public GuiElementBuilder buildNavigationBar(int index) {
        if (index == 7 && player.checkPermission(ItsOurs.id("permissions/default"), PermissionLevel.GAMEMASTERS)) {
            return switchElement(Items.COOKED_BEEF, "claimlist.default", new DefaultFlagsGui(context, Flag.flag()));
        }
        return super.buildNavigationBar(index);
    }
}
