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

import com.mojang.blaze3d.platform.InputConstants;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.logging.DhLogger;
import com.seibel.distanthorizons.core.logging.DhLoggerBuilder;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * DistantEra: built-in zoom key (C by default). <br><br>
 *
 * Holding the key narrows the field of view; DH's zoom detection
 * ({@link com.seibel.distanthorizons.core.render.CameraZoom}) sees the narrower
 * projection like it would for a spyglass or a zoom mod and raises the LOD quality
 * in the zoomed direction. <br><br>
 *
 * Only uses NeoForge events (no mixin). Turned off automatically when another
 * zoom mod is installed so the two don't fight over the same key and FOV.
 */
public class NeoforgeNativeZoom
{
	public static final NeoforgeNativeZoom INSTANCE = new NeoforgeNativeZoom();

	private static final DhLogger LOGGER = new DhLoggerBuilder().build();

	public static final KeyMapping ZOOM_KEY = new KeyMapping(
		"key.distanthorizons.zoom",
		KeyConflictContext.IN_GAME,
		InputConstants.Type.KEYSYM,
		GLFW.GLFW_KEY_C,
		"key.categories.distanthorizons");

	/** mod ids of zoom mods that would conflict with this key */
	private static final String[] OTHER_ZOOM_MOD_IDS = { "zoomify", "ok_zoomer", "logical_zoom", "wi_zoom", "zoomed" };

	private static final double MIN_MAGNIFICATION = 1.1;
	private static final double MAX_MAGNIFICATION = 50.0;
	/** each mouse wheel notch multiplies/divides the magnification by this */
	private static final double SCROLL_STEP = 1.25;
	/** how fast the smooth zoom converges, higher is faster */
	private static final double SMOOTHING_PER_SECOND = 14.0;


	private Boolean otherZoomModInstalled = null;

	private boolean zooming = false;
	private double targetMagnification = 1.0;
	private double currentMagnification = 1.0;
	private long lastFovUpdateNanos = 0;



	private NeoforgeNativeZoom() { }

	/** Registered on the mod event bus (client only). */
	public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) { event.register(ZOOM_KEY); }



	//========//
	// events //
	//========//
	//region

	@SubscribeEvent
	public void onClientTick(ClientTickEvent.Post event)
	{
		Minecraft mc = Minecraft.getInstance();
		boolean wantsZoom = this.isEnabled()
			&& mc.player != null
			&& mc.screen == null
			&& ZOOM_KEY.isDown();

		if (wantsZoom && !this.zooming)
		{
			// every press starts from the configured magnification
			this.targetMagnification = clampMagnification(Config.Client.Advanced.NativeZoom.zoomMagnification.get());
		}
		this.zooming = wantsZoom;
	}

	@SubscribeEvent
	public void onComputeFov(ViewportEvent.ComputeFov event)
	{
		// the held item is rendered with its own fixed FOV, leave it alone
		if (!event.usedConfiguredFov())
		{
			return;
		}

		long now = System.nanoTime();
		double deltaSeconds = (this.lastFovUpdateNanos == 0) ? 0.0 : (now - this.lastFovUpdateNanos) / 1_000_000_000.0;
		deltaSeconds = Math.max(0.0, Math.min(deltaSeconds, 0.25));
		this.lastFovUpdateNanos = now;

		double goal = this.zooming ? this.targetMagnification : 1.0;
		if (Config.Client.Advanced.NativeZoom.smoothZoom.get())
		{
			// interpolate in log space so zooming in and out feel symmetrical
			double t = 1.0 - Math.exp(-SMOOTHING_PER_SECOND * deltaSeconds);
			double logCurrent = Math.log(this.currentMagnification);
			this.currentMagnification = Math.exp(logCurrent + (Math.log(goal) - logCurrent) * t);
			if (Math.abs(this.currentMagnification - goal) < 0.001)
			{
				this.currentMagnification = goal;
			}
		}
		else
		{
			this.currentMagnification = goal;
		}

		if (this.currentMagnification > 1.0001)
		{
			event.setFOV(magnifiedFov(event.getFOV(), this.currentMagnification));
		}
	}

	@SubscribeEvent
	public void onMouseScroll(InputEvent.MouseScrollingEvent event)
	{
		if (!this.zooming
			|| !Config.Client.Advanced.NativeZoom.scrollToAdjustZoom.get())
		{
			return;
		}

		double scrollDelta = event.getScrollDeltaY();
		if (scrollDelta == 0.0)
		{
			return;
		}

		this.targetMagnification = clampMagnification(this.targetMagnification * Math.pow(SCROLL_STEP, scrollDelta));
		// don't change the selected hotbar slot while zooming
		event.setCanceled(true);
	}

	@SubscribeEvent
	public void onPlayerTurn(CalculatePlayerTurnEvent event)
	{
		if (this.currentMagnification <= 1.0001
			|| !Config.Client.Advanced.NativeZoom.scaleMouseSensitivity.get())
		{
			return;
		}

		// Minecraft turns by 8 * (sensitivity * 0.6 + 0.2)^3,
		// divide that by the magnification so the view moves at the same apparent speed
		double base = event.getMouseSensitivity() * 0.6 + 0.2;
		double scaledBase = base / Math.cbrt(this.currentMagnification);
		// a scaled base of 0 means no turning at all, keep a tiny bit of movement
		event.setMouseSensitivity(Math.max(-0.33, (scaledBase - 0.2) / 0.6));
	}

	//endregion



	//=========//
	// helpers //
	//=========//
	//region

	private boolean isEnabled()
	{
		if (!Config.Client.Advanced.NativeZoom.enableNativeZoom.get())
		{
			return false;
		}

		if (this.otherZoomModInstalled == null)
		{
			this.otherZoomModInstalled = false;
			for (String modId : OTHER_ZOOM_MOD_IDS)
			{
				if (ModList.get().isLoaded(modId))
				{
					LOGGER.info("Zoom mod [" + modId + "] detected, DistantEra's zoom key is disabled to avoid conflicts. DH still raises the LOD quality when that mod zooms.");
					this.otherZoomModInstalled = true;
					break;
				}
			}
		}
		return !this.otherZoomModInstalled;
	}

	private static double clampMagnification(double magnification) { return Math.max(MIN_MAGNIFICATION, Math.min(MAX_MAGNIFICATION, magnification)); }

	/** angular zoom: tan(newFov / 2) = tan(fov / 2) / magnification */
	private static double magnifiedFov(double fovDegrees, double magnification)
	{
		double halfFov = Math.toRadians(fovDegrees) / 2.0;
		return Math.toDegrees(2.0 * Math.atan(Math.tan(halfFov) / magnification));
	}

	//endregion

}
