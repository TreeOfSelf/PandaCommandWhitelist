package me.TreeOfSelf.PandaCommandWhitelist;

import net.minecraft.commands.CommandPermissionLevels;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PandaCommandWhitelist implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("panda-command-whitelist");

	@Override
	public void onInitialize() {
		CommandWhiteListConfig.init();
		registerCommands();
		ServerTickEvents.END_SERVER_TICK.register(PandaCommandWhitelist::checkPermissionChanges);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> heldNodes.remove(handler.getPlayer().getUUID()));
		LOGGER.info("PandaCommandWhitelist Started!");
	}

	private void registerCommands() {
		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> {
			dispatcher.register(Commands.literal("pcw")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_ADMINS))
				.then(Commands.literal("reload")
					.executes(context -> {
						CommandWhiteListConfig.reload();
						resendAll(context.getSource().getServer());
						context.getSource().sendSuccess(() -> Component.literal("PandaCommandWhitelist config reloaded!").withStyle(ChatFormatting.GREEN), true);
						return 1;
					})
				)
			);
		});
	}

	// Nodes from the "permissions" config each online player had at the last check
	private static final Map<UUID, Set<String>> heldNodes = new HashMap<>();

	// Once a second: a player whose configured permission nodes changed gets their command list resent,
	// so newly allowed commands show up (and lost ones go red) without relogging
	private static void checkPermissionChanges(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) return;
		Set<String> nodes = CommandWhiteListConfig.getPermissionNodes();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Set<String> held = new HashSet<>();
			for (String node : nodes) {
				if (Permissions.check(player, node)) held.add(node);
			}
			Set<String> before = heldNodes.put(player.getUUID(), held);
			if (before != null && !before.equals(held)) server.getCommands().sendCommands(player);
		}
	}

	private static void resendAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) server.getCommands().sendCommands(player);
	}
}
