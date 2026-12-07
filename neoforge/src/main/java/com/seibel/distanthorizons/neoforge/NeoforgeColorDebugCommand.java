/*
 *    This file is part of DistantEra, a fork of the Distant Horizons mod,
 *    licensed under the GNU LGPL v3 License.
 *
 *    Copyright (C) 2026 DistantEra contributors
 *
 *    This program is free software: you can redistribute it and/or modify
 *    it under the terms of the GNU Lesser General Public License as published by
 *    the Free Software Foundation, version 3.
 *
 *    This program is distributed in the hope that it will be useful,
 *    but WITHOUT ANY WARRANTY; without even the implied warranty of
 *    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *    GNU Lesser General Public License for more details.
 *
 *    You should have received a copy of the GNU Lesser General Public License
 *    along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.seibel.distanthorizons.neoforge;

#if MC_VER == MC_1_21_1
import com.seibel.distanthorizons.common.wrappers.block.ColorFallbackTracker;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.logging.DhLogger;
import com.seibel.distanthorizons.core.logging.DhLoggerBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

import java.util.Map;

/**
 * DistantEra: debug client command {@code /distantera colors},
 * lists the blocks whose LOD color/texture went through a fallback (see {@link ColorFallbackTracker}). <br>
 * Only registered when {@code enableColorDebugCommand} is on.
 */
public class NeoforgeColorDebugCommand
{
	private static final DhLogger LOGGER = new DhLoggerBuilder().build();
	/** the full list always goes to the log, the chat only shows the start */
	private static final int MAX_CHAT_LINES = 40;



	public static void onRegisterClientCommands(RegisterClientCommandsEvent event)
	{
		if (!Config.Client.Advanced.Debugging.enableColorDebugCommand.get())
		{
			return;
		}

		event.getDispatcher().register(
			Commands.literal("distantera")
				.then(Commands.literal("colors")
					.executes(context -> listFallbacks(context.getSource()))));
	}

	private static int listFallbacks(CommandSourceStack source)
	{
		Map<String, String> fallbacks = ColorFallbackTracker.getFallbacks();
		if (fallbacks.isEmpty())
		{
			source.sendSuccess(() -> Component.literal("[DistantEra] No block needed a LOD color fallback (since the last resource reload)."), false);
			return 0;
		}

		source.sendSuccess(() -> Component.literal("[DistantEra] " + fallbacks.size() + " LOD color fallback(s), full list in the log:").withStyle(ChatFormatting.YELLOW), false);
		LOGGER.info("[DistantEra] " + fallbacks.size() + " LOD color fallback(s):");

		int lineCount = 0;
		for (Map.Entry<String, String> entry : fallbacks.entrySet())
		{
			String line = entry.getKey() + ": " + entry.getValue();
			LOGGER.info("  " + line);
			if (lineCount < MAX_CHAT_LINES)
			{
				source.sendSuccess(() -> Component.literal(" - " + line), false);
			}
			lineCount++;
		}

		if (lineCount > MAX_CHAT_LINES)
		{
			int hidden = lineCount - MAX_CHAT_LINES;
			source.sendSuccess(() -> Component.literal(" ... and " + hidden + " more (see the log)").withStyle(ChatFormatting.GRAY), false);
		}
		return lineCount;
	}

}
#else
public class NeoforgeColorDebugCommand { }
#endif
