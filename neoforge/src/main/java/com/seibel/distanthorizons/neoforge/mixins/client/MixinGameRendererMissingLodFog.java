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

package com.seibel.distanthorizons.neoforge.mixins.client;

#if MC_VER == MC_1_21_1
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.seibel.distanthorizons.core.render.missingLodFog.MissingLodFogHandler;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * DistantEra: draws the missing LOD fog over the shader pack's final image. <br><br>
 *
 * Iris runs the pack's composite and final passes when {@code LevelRenderer.renderLevel} returns,
 * so right after that call Minecraft's main framebuffer holds the final image
 * and its depth texture still holds the scene's depth (it's cleared before the hand is drawn).
 * Does nothing without a shader pack.
 */
@Mixin(GameRenderer.class)
public class MixinGameRendererMissingLodFog
{
	@Inject(
		method = "renderLevel",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
			shift = At.Shift.AFTER
		),
		// another mod changing this call shouldn't crash the game, the fog would just be missing with shader packs
		require = 0
	)
	private void distantEra$renderMissingLodFogOverShaderPack(DeltaTracker deltaTracker, CallbackInfo callback)
	{
		RenderTarget mainTarget = Minecraft.getInstance().getMainRenderTarget();
		MissingLodFogHandler.INSTANCE.renderOverShaderPack(
			mainTarget.frameBufferId, mainTarget.getDepthTextureId(),
			mainTarget.width, mainTarget.height);
	}

}

#else
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Entity.class)
public class MixinGameRendererMissingLodFog {}
#endif
