package com.github.xandergos.terraindiffusionmc.world;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

import java.util.function.Predicate;

/**
 * Who may use Orogeny's teleport and debug commands (/orogeny-find, /orogeny-column): operators (permission level 2,
 * like /tp), the server console, and in singleplayer the world's owner even with cheats off.
 *
 * <p>NeoForge 26.4.0.x command trees only serialize vanilla permission checks, so these commands stay visible in the
 * command tree and the access rule is enforced before they run instead of in the tree's {@code requires} predicate.
 */
public final class CommandAccess {
    private static final Predicate<CommandSourceStack> OPERATORS = Commands.hasPermission(
            new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER));

    private CommandAccess() {
    }

    /** Returns whether the command may run; otherwise tells the sender why and returns false. */
    public static boolean check(CommandSourceStack source) {
        if (operatorOrOwner(source)) return true;
        source.sendFailure(Component.translatable("orogeny.command.denied"));
        return false;
    }

    public static boolean operatorOrOwner(CommandSourceStack source) {
        if (OPERATORS.test(source)) return true;
        ServerPlayer player = source.getPlayer();
        return player != null && source.getServer().isSingleplayer()
                && source.getServer().isSingleplayerOwner(player.nameAndId());
    }
}
