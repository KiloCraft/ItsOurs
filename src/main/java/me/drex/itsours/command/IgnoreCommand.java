package me.drex.itsours.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import me.drex.itsours.ItsOurs;
import me.drex.itsours.user.PlayerData;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.PermissionLevel;

public class IgnoreCommand extends ToggleCommand {

    public static final IgnoreCommand INSTANCE = new IgnoreCommand();

    private IgnoreCommand() {
        super("ignore", PlayerData::ignore, PlayerData::setIgnore, "text.itsours.commands.ignore");
    }

    @Override
    protected void register(LiteralArgumentBuilder<CommandSourceStack> literal) {
        super.register(literal.requires(PermissionPredicates.require(ItsOurs.id("ignore"), PermissionLevel.GAMEMASTERS)));
    }

}
