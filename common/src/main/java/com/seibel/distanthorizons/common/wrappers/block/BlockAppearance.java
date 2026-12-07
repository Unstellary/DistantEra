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

#if MC_VER == MC_1_21_1
import com.seibel.distanthorizons.core.logging.DhLogger;
import com.seibel.distanthorizons.core.logging.DhLoggerBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
#endif

/**
 * DistantEra: replaces a block by the block it looks like
 * before DH computes its LOD color. <br><br>
 *
 * Needed for "facade" blocks like Create's copycats: their block state is
 * always the copycat block, the material they copy is stored in their block entity.
 * Without this, LODs show the copycat's base texture instead of the copied material. <br><br>
 *
 * The common module can't use loader APIs, so the loader registers a {@link Resolver}
 * (NeoForge uses {@code IBlockExtension#getAppearance}). Without one nothing changes.
 */
public class BlockAppearance
{
	#if MC_VER == MC_1_21_1

	private static final DhLogger LOGGER = new DhLoggerBuilder().build();
	private static final Set<String> LOGGED_ERRORS = Collections.newSetFromMap(new ConcurrentHashMap<>());

	@Nullable
	private static volatile Resolver resolver = null;



	public interface Resolver
	{
		/**
		 * Must be fast, it's called for every block DH reads.
		 * @return true if this block may look like another block
		 */
		boolean canChangeAppearance(BlockState state);

		/**
		 * @param extraBlockEntities block entities that aren't stored in the chunk itself
		 *                           (chunks DH reads straight from the region files), may be null
		 * @return the block this one looks like, {@code state} if it can't be determined
		 */
		BlockState getAppearance(BlockState state, ChunkAccess chunk, BlockPos pos, @Nullable Map<BlockPos, BlockEntity> extraBlockEntities);
	}



	public static void setResolver(@Nullable Resolver newResolver) { resolver = newResolver; }

	/** @return true if the given block's LOD color may come from another block */
	public static boolean canChangeAppearance(BlockState state)
	{
		Resolver currentResolver = resolver;
		return currentResolver != null && currentResolver.canChangeAppearance(state);
	}

	/** @return the block {@code state} looks like, or {@code state} itself */
	public static BlockState resolve(BlockState state, ChunkAccess chunk, BlockPos pos, @Nullable Map<BlockPos, BlockEntity> extraBlockEntities)
	{
		Resolver currentResolver = resolver;
		if (currentResolver == null
			|| !currentResolver.canChangeAppearance(state))
		{
			return state;
		}

		try
		{
			BlockState appearance = currentResolver.getAppearance(state, chunk, pos, extraBlockEntities);
			return (appearance == null) ? state : appearance;
		}
		catch (Exception e)
		{
			// a mod's appearance code failing shouldn't break the LOD, keep the original block
			String blockName = state.getBlock().getClass().getName();
			if (LOGGED_ERRORS.add(blockName))
			{
				LOGGER.warn("Unable to get the appearance of block [" + blockName + "], its own texture will be used for LODs. This is only logged once per block type. Error: [" + e.getMessage() + "].", e);
			}
			return state;
		}
	}

	#endif
}
