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
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.config.eventHandlers.presets.EDistantEraPreset;
import com.seibel.distanthorizons.core.logging.DhLogger;
import com.seibel.distanthorizons.core.logging.DhLoggerBuilder;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DistantEra: unattended in-game test runner for the dev client (captures and fps measurements). <br>
 * Does nothing unless the JVM is started with {@code -Ddistantera.autotest=<script file>}. <br><br>
 *
 * The game never grabs the mouse while it runs: an invisible screen stays open
 * (the world renders normally behind it, the game isn't paused). <br><br>
 *
 * Script, one command per line ({@code #} starts a comment):
 * <pre>
 * wait SECONDS                     waits (the game keeps rendering)
 * cmd COMMAND                      runs a chat command (without the slash)
 * locate BIOME                     /locate biome BIOME and remembers the position
 * tplocate Y YAW PITCH [DX DZ]     teleports to the located position
 * preset PERF|LOW|MEDIUM|HIGH      sets the DistantEra preset (applied ~3s later)
 * shaders on|off                   turns the Iris shader pack on or off
 * pack FILE NAME                   switches to another shader pack (and turns shaders on)
 * fog on|off                       missing LOD fog
 * textures on|off                  textured LODs
 * hud on|off                       hides the HUD
 * zoom on|off                      holds the native zoom key
 * colors                           lists the LOD color fallbacks
 * shot NAME                        screenshot (screenshots/autotest_NAME.png)
 * fps NAME SECONDS                 measures the frame rate, appended to autotest-results.txt
 * log TEXT                         writes a line in the results
 * quit                             closes the game
 * </pre>
 */
public class NeoforgeAutoTest
{
	private static final DhLogger LOGGER = new DhLoggerBuilder().build();
	private static final Pattern LOCATE_PATTERN = Pattern.compile("\\[(-?\\d+), ~, (-?\\d+)\\]");

	private static NeoforgeAutoTest instance = null;

	private final List<String> lines;
	private final Path resultsFile;
	private int lineIndex = 0;
	private long waitUntilNs = 0;
	private boolean started = false;

	private Integer locatedX = null;
	private Integer locatedZ = null;

	// fps measurement
	private String fpsName = null;
	private long fpsEndNs = 0;
	private long lastFrameNs = 0;
	private final ArrayList<Long> frameTimesNs = new ArrayList<>();



	public static void tryRegister()
	{
		String scriptPath = System.getProperty("distantera.autotest");
		if (scriptPath == null || scriptPath.isEmpty())
		{
			return;
		}

		try
		{
			List<String> lines = Files.readAllLines(Paths.get(scriptPath), StandardCharsets.UTF_8);
			instance = new NeoforgeAutoTest(lines, Paths.get("autotest-results.txt"));
			NeoForge.EVENT_BUS.addListener(instance::onClientTick);
			NeoForge.EVENT_BUS.addListener(instance::onRenderFrame);
			NeoForge.EVENT_BUS.addListener(instance::onChat);
			LOGGER.info("[DistantEra autotest] script loaded: [" + scriptPath + "], " + lines.size() + " lines");
		}
		catch (IOException e)
		{
			LOGGER.error("[DistantEra autotest] can't read the script [" + scriptPath + "]", e);
		}
	}

	private NeoforgeAutoTest(List<String> lines, Path resultsFile)
	{
		this.lines = lines;
		this.resultsFile = resultsFile;
	}



	//========//
	// events //
	//========//

	private void onRenderFrame(RenderFrameEvent.Post event)
	{
		if (this.fpsName == null)
		{
			return;
		}

		long now = System.nanoTime();
		if (this.lastFrameNs != 0)
		{
			this.frameTimesNs.add(now - this.lastFrameNs);
		}
		this.lastFrameNs = now;

		if (now >= this.fpsEndNs)
		{
			this.finishFps();
		}
	}

	private void onChat(ClientChatReceivedEvent event)
	{
		Matcher matcher = LOCATE_PATTERN.matcher(event.getMessage().getString());
		if (matcher.find())
		{
			this.locatedX = Integer.parseInt(matcher.group(1));
			this.locatedZ = Integer.parseInt(matcher.group(2));
			this.result("located " + this.locatedX + " " + this.locatedZ);
		}
	}

	private void onClientTick(ClientTickEvent.Post event)
	{
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null)
		{
			return;
		}

		if (!this.started)
		{
			this.started = true;
			this.result("=== autotest started");
		}

		// never let the game grab the mouse
		if (mc.screen == null)
		{
			mc.setScreen(new InvisibleScreen());
		}

		if (this.fpsName != null
			|| System.nanoTime() < this.waitUntilNs)
		{
			return;
		}

		while (this.lineIndex < this.lines.size())
		{
			String line = this.lines.get(this.lineIndex++).trim();
			if (line.isEmpty() || line.startsWith("#"))
			{
				continue;
			}

			try
			{
				if (this.run(mc, line))
				{
					// this command takes time
					return;
				}
			}
			catch (Exception e)
			{
				this.result("ERROR on [" + line + "]: " + e);
				LOGGER.error("[DistantEra autotest] error on [" + line + "]", e);
			}
		}
	}



	//==========//
	// commands //
	//==========//

	/** @return true if the script must wait before the next line */
	private boolean run(Minecraft mc, String line)
	{
		String[] parts = line.split("\\s+");
		String command = parts[0];
		String rest = line.substring(command.length()).trim();

		switch (command)
		{
			case "wait":
				this.waitUntilNs = System.nanoTime() + (long) (Double.parseDouble(parts[1]) * 1_000_000_000L);
				return true;
			case "cmd":
				mc.player.connection.sendCommand(rest);
				return false;
			case "locate":
				this.locatedX = null;
				this.locatedZ = null;
				mc.player.connection.sendCommand("locate biome " + rest);
				// locating can take a moment
				this.waitUntilNs = System.nanoTime() + 3_000_000_000L;
				return true;
			case "tplocate":
			{
				if (this.locatedX == null)
				{
					this.result("tplocate: nothing located");
					return false;
				}
				int dx = (parts.length > 5) ? Integer.parseInt(parts[4]) : 0;
				int dz = (parts.length > 5) ? Integer.parseInt(parts[5]) : 0;
				String tp = "tp @s " + (this.locatedX + dx) + " " + parts[1] + " " + (this.locatedZ + dz) + " " + parts[2] + " " + parts[3];
				mc.player.connection.sendCommand(tp);
				this.result(tp);
				return false;
			}
			case "preset":
				Config.Client.distantEraPreset.set(EDistantEraPreset.valueOf(parts[1].toUpperCase()));
				this.result("preset " + parts[1]);
				return false;
			case "shaders":
				IrisApi.getInstance().getConfig().setShadersEnabledAndApply(parts[1].equals("on"));
				this.result("shaders " + parts[1]);
				return false;
			case "pack":
			{
				// Iris internals through reflection: the public API can't pick a pack
				String packName = rest;
				try
				{
					Class<?> irisClass = Class.forName("net.irisshaders.iris.Iris");
					Object irisConfig = irisClass.getMethod("getIrisConfig").invoke(null);
					irisConfig.getClass().getMethod("setShaderPackName", String.class).invoke(irisConfig, packName);
					irisConfig.getClass().getMethod("setShadersEnabled", boolean.class).invoke(irisConfig, true);
					irisConfig.getClass().getMethod("save").invoke(irisConfig);
					irisClass.getMethod("reload").invoke(null);
					this.result("pack " + packName);
				}
				catch (ReflectiveOperationException e)
				{
					this.result("pack: can't switch to [" + packName + "]: " + e);
				}
				return false;
			}
			case "fog":
				Config.Client.Advanced.Graphics.Fog.MissingLodFog.enableMissingLodFog.set(parts[1].equals("on"));
				return false;
			case "textures":
				Config.Client.Advanced.Graphics.Texture.enableTexturedLods.set(parts[1].equals("on"));
				return false;
			case "zoom":
				NeoforgeNativeZoom.INSTANCE.forcedByAutoTest = parts[1].equals("on");
				this.result("zoom " + parts[1]);
				return false;
			case "colors":
			{
				java.util.Map<String, String> fallbacks = com.seibel.distanthorizons.common.wrappers.block.ColorFallbackTracker.getFallbacks();
				this.result("colors: " + fallbacks.size() + " fallback(s)");
				for (java.util.Map.Entry<String, String> entry : fallbacks.entrySet())
				{
					this.result("  " + entry.getKey() + ": " + entry.getValue());
				}
				return false;
			}
			case "hud":
				mc.options.hideGui = parts[1].equals("off");
				return false;
			case "shot":
			{
				String fileName = "autotest_" + parts[1] + ".png";
				Screenshot.grab(mc.gameDirectory, fileName, mc.getMainRenderTarget(), (message) -> { });
				this.result("shot " + fileName + " at " + this.position(mc));
				return false;
			}
			case "fps":
				this.fpsName = parts[1];
				this.frameTimesNs.clear();
				this.lastFrameNs = 0;
				this.fpsEndNs = System.nanoTime() + (long) (Double.parseDouble(parts[2]) * 1_000_000_000L);
				return true;
			case "log":
				this.result(rest);
				return false;
			case "quit":
				this.result("=== autotest done");
				mc.stop();
				return true;
			default:
				this.result("unknown command [" + line + "]");
				return false;
		}
	}

	private void finishFps()
	{
		String name = this.fpsName;
		this.fpsName = null;

		long[] times = this.frameTimesNs.stream().mapToLong(Long::longValue).sorted().toArray();
		if (times.length == 0)
		{
			this.result("fps " + name + ": no frames");
			return;
		}

		long total = Arrays.stream(times).sum();
		double averageFps = times.length / (total / 1_000_000_000.0);
		// 1% low: average fps of the slowest 1% frames
		int slowCount = Math.max(1, times.length / 100);
		long slowTotal = 0;
		for (int i = times.length - slowCount; i < times.length; i++)
		{
			slowTotal += times[i];
		}
		double onePercentLow = slowCount / (slowTotal / 1_000_000_000.0);
		double medianMs = times[times.length / 2] / 1_000_000.0;

		this.result(String.format(java.util.Locale.ROOT, "fps %s: avg %.1f, 1%% low %.1f, median frame %.2f ms, %d frames, at %s",
			name, averageFps, onePercentLow, medianMs, times.length, this.position(Minecraft.getInstance())));
	}

	private String position(Minecraft mc)
	{
		return String.format(java.util.Locale.ROOT, "(%.1f, %.1f, %.1f) yaw %.0f pitch %.0f",
			mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot());
	}

	private void result(String text)
	{
		LOGGER.info("[DistantEra autotest] " + text);
		try
		{
			Files.write(this.resultsFile, (java.time.LocalTime.now().withNano(0) + " " + text + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
				StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		}
		catch (IOException e)
		{
			LOGGER.warn("[DistantEra autotest] can't write the results", e);
		}
	}



	/** keeps the mouse free, draws nothing and doesn't pause the game */
	private static class InvisibleScreen extends Screen
	{
		InvisibleScreen() { super(Component.literal("DistantEra autotest")); }

		@Override public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) { }
		@Override public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) { }
		@Override public boolean isPauseScreen() { return false; }
		@Override public boolean shouldCloseOnEsc() { return false; }
	}

}
#else
public class NeoforgeAutoTest
{
	public static void tryRegister() { }
}
#endif
