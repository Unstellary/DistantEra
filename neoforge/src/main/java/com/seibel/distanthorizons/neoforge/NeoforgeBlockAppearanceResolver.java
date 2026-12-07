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
import com.seibel.distanthorizons.common.wrappers.block.BlockAppearance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.common.extensions.IBlockExtension;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DistantEra: uses NeoForge's facade API ({@link IBlockExtension#getAppearance})
 * so LODs of copycats and other facade blocks use the color of the block they copy.
 */
public class NeoforgeBlockAppearanceResolver implements BlockAppearance.Resolver
{
	/** the faces asked for, in order, the first one that gives another block wins */
	private static final Direction[] QUERY_SIDES = { Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN };

	/** whether a block class overrides {@code getAppearance}, cached since reflection is slow */
	private final ConcurrentHashMap<Class<?>, Boolean> overridesAppearanceByClass = new ConcurrentHashMap<>();



	@Override
	public boolean canChangeAppearance(BlockState state)
	{
		// facades store what they copy in their block entity,
		// checking that first keeps this cheap for normal blocks
		if (!state.hasBlockEntity())
		{
			return false;
		}
		return this.overridesAppearanceByClass.computeIfAbsent(state.getBlock().getClass(), NeoforgeBlockAppearanceResolver::overridesGetAppearance);
	}

	@Override
	public BlockState getAppearance(BlockState state, ChunkAccess chunk, BlockPos pos, @Nullable Map<BlockPos, BlockEntity> extraBlockEntities)
	{
		ChunkView view = new ChunkView(chunk, extraBlockEntities);
		BlockPos immutablePos = pos.immutable();
		for (Direction side : QUERY_SIDES)
		{
			BlockPos queryPos = immutablePos.relative(side);
			BlockState appearance = state.getAppearance(view, immutablePos, side, view.getBlockState(queryPos), queryPos);
			if (appearance != null
				&& appearance != state
				&& !appearance.isAir())
			{
				return appearance;
			}
		}
		return state;
	}

	private static boolean overridesGetAppearance(Class<?> blockClass)
	{
		try
		{
			Class<?> declaringClass = blockClass.getMethod("getAppearance",
				BlockState.class, BlockAndTintGetter.class, BlockPos.class, Direction.class, BlockState.class, BlockPos.class)
				.getDeclaringClass();
			return declaringClass != IBlockExtension.class
				&& declaringClass != Block.class;
		}
		catch (NoSuchMethodException e)
		{
			return false;
		}
	}



	//============//
	// chunk view //
	//============//

	/**
	 * Read only view of a single chunk for {@code getAppearance}.
	 * Blocks outside the chunk read as air, lighting and tint aren't available.
	 */
	private static class ChunkView implements BlockAndTintGetter
	{
		private final ChunkAccess chunk;
		@Nullable
		private final Map<BlockPos, BlockEntity> extraBlockEntities;

		ChunkView(ChunkAccess chunk, @Nullable Map<BlockPos, BlockEntity> extraBlockEntities)
		{
			this.chunk = chunk;
			this.extraBlockEntities = extraBlockEntities;
		}

		private boolean isInChunk(BlockPos pos)
		{
			return (pos.getX() >> 4) == this.chunk.getPos().x
				&& (pos.getZ() >> 4) == this.chunk.getPos().z
				&& !this.chunk.isOutsideBuildHeight(pos);
		}

		@Override
		@Nullable
		public BlockEntity getBlockEntity(BlockPos pos)
		{
			if (this.extraBlockEntities != null)
			{
				BlockEntity blockEntity = this.extraBlockEntities.get(pos);
				if (blockEntity != null)
				{
					return blockEntity;
				}
			}
			return this.isInChunk(pos) ? this.chunk.getBlockEntity(pos) : null;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) { return this.isInChunk(pos) ? this.chunk.getBlockState(pos) : Blocks.AIR.defaultBlockState(); }

		@Override
		public FluidState getFluidState(BlockPos pos) { return this.getBlockState(pos).getFluidState(); }

		@Override
		public int getHeight() { return this.chunk.getHeight(); }

		@Override
		public int getMinBuildHeight() { return this.chunk.getMinBuildHeight(); }

		@Override
		public float getShade(Direction direction, boolean shade) { return 1.0f; }

		@Override
		public LevelLightEngine getLightEngine() { throw new UnsupportedOperationException("lighting isn't available when resolving a block's appearance for LODs"); }

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver colorResolver) { return -1; }
	}

}
#else
public class NeoforgeBlockAppearanceResolver { }
#endif
