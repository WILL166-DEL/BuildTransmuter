package dev.buildtransmuter.deathmatch;

import java.util.function.Function;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import dev.buildtransmuter.BuildTransmuter;

/** {@code /deathmatch}: everyone may see the time left; the rest needs operator rights or cheats. */
public final class DeathmatchCommand {
	private DeathmatchCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("deathmatch")
				.executes(context -> run(context.getSource(), DeathmatchCommand::status))
				.then(admin("start").executes(context -> run(context.getSource(),
						match -> match.startSoon() ? text("started") : text("already_running"))))
				.then(admin("stop").executes(context -> run(context.getSource(),
						match -> match.stop() ? text("stopped") : text("not_running"))))
				.then(admin("timer").then(Commands.argument("minutes", IntegerArgumentType.integer(1, 1440)).executes(context -> {
					int minutes = IntegerArgumentType.getInteger(context, "minutes");
					return run(context.getSource(), match -> {
						match.setSecondsLeft(minutes * 60);
						return text("timer_set", minutes);
					});
				}))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
		return Commands.literal(name).requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
	}

	private static int run(CommandSourceStack source, Function<Deathmatch, Component> action) {
		Deathmatch match = Deathmatch.get();

		if (match == null) {
			source.sendFailure(text("unavailable"));
			return 0;
		}

		Component answer = action.apply(match);
		source.sendSuccess(() -> answer, false);
		return 1;
	}

	private static Component status(Deathmatch match) {
		if (match.phase() != Deathmatch.Phase.WAITING) {
			return text("status_running", match.fightersLeft());
		}

		if (!BuildTransmuter.config().deathmatchEnabled) {
			return text("status_off");
		}

		return match.isDone() ? text("status_done") : text("status_timer", Deathmatch.clock(match.secondsLeft()));
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("command.buildtransmuter.deathmatch." + key, args);
	}
}
