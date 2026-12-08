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

package com.seibel.distanthorizons.common.wrappers.block;

import com.seibel.distanthorizons.core.logging.DhLogger;
import com.seibel.distanthorizons.core.logging.DhLoggerBuilder;
import com.seibel.distanthorizons.coreapi.util.ColorUtil;

import java.awt.*;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DistantEra: the last steps of the LOD color fallback chain, and a record of which blocks needed them. <br><br>
 *
 * A block's LOD color or face texture normally comes from its model's quads.
 * When those can't be used (no quads, Minecraft's "missing texture" sprite, an exception...)
 * the chain is: particle sprite, then the block's map color, then a neutral gray.
 * The missing texture sprite (pink and black) is never used as a color. <br><br>
 *
 * Each block + fallback is logged once and listed by the {@code /distantera colors} debug command.
 */
public class ColorFallbackTracker
{
	private static final DhLogger LOGGER = new DhLoggerBuilder().build();

	/** used when nothing else gives a usable color */
	public static final int NEUTRAL_GRAY = ColorUtil.argbToInt(255, 128, 128, 128);

	/** "block (where)" -> what was used instead */
	private static final ConcurrentHashMap<String, String> FALLBACKS = new ConcurrentHashMap<>();



	private ColorFallbackTracker() { }



	/**
	 * @param where which lookup failed, IE "color" or "texture UP"
	 * @param detail what was used instead and why
	 */
	public static void record(BlockStateWrapper blockStateWrapper, String where, String detail)
	{
		String key = blockStateWrapper.getSerialString() + " (" + where + ")";
		if (FALLBACKS.putIfAbsent(key, detail) == null)
		{
			LOGGER.warn("LOD color fallback for [" + key + "]: " + detail);
		}
	}

	/**
	 * Last steps of the fallback chain: the block's map color, or a neutral gray if it has none.
	 * @param reason why the model and particle sprite couldn't be used
	 */
	public static int getMapColorOrGray(BlockStateWrapper blockStateWrapper, String where, String reason)
	{
		Color mapColor = blockStateWrapper.getMapColor();
		if (mapColor != null
			&& (mapColor.getRGB() & 0x00FF_FFFF) != 0) // MapColor.NONE is black
		{
			record(blockStateWrapper, where, reason + ", using the map color");
			return ColorUtil.argbToInt(255, mapColor.getRed(), mapColor.getGreen(), mapColor.getBlue());
		}

		record(blockStateWrapper, where, reason + ", using neutral gray (no map color)");
		return NEUTRAL_GRAY;
	}

	/** sorted copy, "block (where)" -> what was used instead */
	public static Map<String, String> getFallbacks() { return new TreeMap<>(FALLBACKS); }

	/** called when the color/texture caches are cleared, the blocks will be resolved again */
	public static void clear() { FALLBACKS.clear(); }

}
