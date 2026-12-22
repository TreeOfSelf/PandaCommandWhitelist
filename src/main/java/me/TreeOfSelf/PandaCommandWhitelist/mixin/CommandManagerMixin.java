package me.TreeOfSelf.PandaCommandWhitelist.mixin;

import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import me.TreeOfSelf.PandaCommandWhitelist.CommandWhiteListConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.*;

@Mixin(SuggestionBox.class)
public class CommandManagerMixin {

	@Unique
	private static final ThreadLocal<Deque<String>> COMMAND_PATH = ThreadLocal.withInitial(ArrayDeque::new);

	@Inject(method = "fillUsableCommands", at = @At("HEAD"))
	private static <S> void beforeFillUsableCommands(CommandNode<S> source, CommandNode<S> target,
													 S commandFilter, Map<CommandNode<S>, CommandNode<S>> converted,
													 CallbackInfo ci) {
		if (target instanceof LiteralCommandNode) {
			COMMAND_PATH.get().addLast(((LiteralCommandNode<?>) target).getLiteral());
		}
	}

	@Inject(method = "fillUsableCommands", at = @At("RETURN"))
	private static <S> void afterFillUsableCommands(CommandNode<S> source, CommandNode<S> target,
													S commandFilter, Map<CommandNode<S>, CommandNode<S>> converted,
													CallbackInfo ci) {
		if (target instanceof LiteralCommandNode && !COMMAND_PATH.get().isEmpty()) {
			COMMAND_PATH.get().removeLast();
		}
	}

	@Redirect(method = "fillUsableCommands", at = @At(value = "INVOKE", target = "Lcom/mojang/brigadier/tree/CommandNode;canUse(Ljava/lang/Object;)Z"))
	private static <S> boolean checkCanUse(CommandNode<S> commandNode, Object source) {
		if (!commandNode.canUse((S) source)) {
			return false;
		}

		// Sent to a player: their command tree is filtered through their suggestion context
		if (!(source instanceof ServerPlayerSuggestionContext context)) {
			return true;
		}
		CommandSourceStack stack = ((ServerPlayerSuggestionContextAccessor) context).pcw$player().createCommandSourceStack();

		if (stack.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.ADMINS))) {
			return true;
		}

		if (!(commandNode instanceof LiteralCommandNode)) {
			return true;
		}

		List<String> pathParts = new ArrayList<>(COMMAND_PATH.get());
		pathParts.add(((LiteralCommandNode<?>) commandNode).getLiteral());

		if (pathParts.isEmpty()) {
			return true;
		}

		String fullPath = String.join(" ", pathParts);
		List<String> allowedCommands = CommandWhiteListConfig.getCommandsFor(stack);

		for (String whitelisted : allowedCommands) {
			if (whitelisted.equals(fullPath)) {
				return true;
			}

			if (whitelisted.endsWith(" *")) {
				String baseCommand = whitelisted.substring(0, whitelisted.length() - 2);
				if (fullPath.equals(baseCommand) || fullPath.startsWith(baseCommand + " ")) {
					return true;
				}
			}
		}

		return false;
	}
}
