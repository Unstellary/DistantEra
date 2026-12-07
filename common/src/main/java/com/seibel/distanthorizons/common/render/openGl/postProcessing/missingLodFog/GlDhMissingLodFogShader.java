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

package com.seibel.distanthorizons.common.render.openGl.postProcessing.missingLodFog;

import com.seibel.distanthorizons.api.enums.config.EDhApiDepthDirection;
import com.seibel.distanthorizons.api.enums.config.EDhApiDepthRange;
import com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer;
import com.seibel.distanthorizons.common.render.openGl.glObject.shader.GlShaderProgram;
import com.seibel.distanthorizons.common.render.openGl.postProcessing.GlScreenQuad;
import com.seibel.distanthorizons.common.render.openGl.util.GlAbstractShaderRenderer;
import com.seibel.distanthorizons.common.wrappers.minecraft.MinecraftGLWrapper;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.render.RenderParam;
import com.seibel.distanthorizons.core.render.missingLodFog.MissingLodCoverageMap;
import com.seibel.distanthorizons.core.util.LodUtil;
import com.seibel.distanthorizons.core.util.math.DhMat4f;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.awt.*;

import static com.seibel.distanthorizons.lwjgl.LWJGLServiceProvider.LWJGL;

/**
 * DistantEra: draws the missing LOD fog into its own texture,
 * {@link GlDhMissingLodFogApplyShader} then blends it onto DH's framebuffer.
 */
public class GlDhMissingLodFogShader extends GlAbstractShaderRenderer
{
	public static final GlDhMissingLodFogShader INSTANCE = new GlDhMissingLodFogShader();
	private static final MinecraftGLWrapper GLMC = MinecraftGLWrapper.INSTANCE;

	public int frameBuffer = -1;
	public int coverageTexture = -1;

	private final DhMat4f inverseMvmProjMatrix = new DhMat4f();
	private MissingLodCoverageMap coverageMap;
	private Color fogColor;
	private Color skyColor;
	private float intensity;

	private int uDhDepthTexture;
	private int uCoverageTexture;
	private int uInvMvmProj;
	private int uIsReverseZDepth;
	private int uDepthIsZeroToPositiveOne;
	private int uCoverageUv;
	private int uCameraY;
	private int uHeightMin;
	private int uHeightRange;
	private int uMaxSurfaceY;
	private int uMaxDistance;
	private int uFogColor;
	private int uSkyColor;
	private int uIntensity;



	private GlDhMissingLodFogShader() { }

	@Override
	public void onInit()
	{
		this.shader = new GlShaderProgram(
			"assets/distanthorizons/shaders/shared/gl/quad_apply.vert",
			"assets/distanthorizons/shaders/missing_lod_fog/gl/fog.frag",
			"vPosition"
		);

		this.uDhDepthTexture = this.shader.tryGetUniformLocation("uDhDepthTexture");
		this.uCoverageTexture = this.shader.tryGetUniformLocation("uCoverageTexture");
		this.uInvMvmProj = this.shader.tryGetUniformLocation("uInvMvmProj");
		this.uIsReverseZDepth = this.shader.tryGetUniformLocation("uIsReverseZDepth");
		this.uDepthIsZeroToPositiveOne = this.shader.tryGetUniformLocation("uDepthIsZeroToPositiveOne");
		this.uCoverageUv = this.shader.tryGetUniformLocation("uCoverageUv");
		this.uCameraY = this.shader.tryGetUniformLocation("uCameraY");
		this.uHeightMin = this.shader.tryGetUniformLocation("uHeightMin");
		this.uHeightRange = this.shader.tryGetUniformLocation("uHeightRange");
		this.uMaxSurfaceY = this.shader.tryGetUniformLocation("uMaxSurfaceY");
		this.uMaxDistance = this.shader.tryGetUniformLocation("uMaxDistance");
		this.uFogColor = this.shader.tryGetUniformLocation("uFogColor");
		this.uSkyColor = this.shader.tryGetUniformLocation("uSkyColor");
		this.uIntensity = this.shader.tryGetUniformLocation("uIntensity");
	}

	public void prepare(RenderParam renderParams, MissingLodCoverageMap coverageMap, Color fogColor, Color skyColor, float intensity)
	{
		this.inverseMvmProjMatrix.set(renderParams.dhMvmProjMatrix);
		this.inverseMvmProjMatrix.invert();
		this.coverageMap = coverageMap;
		this.fogColor = fogColor;
		this.skyColor = skyColor;
		this.intensity = intensity;
	}

	@Override
	protected void onApplyUniforms(RenderParam renderParams)
	{
		MissingLodCoverageMap map = this.coverageMap;

		this.shader.setUniform(this.uInvMvmProj, this.inverseMvmProjMatrix);
		this.shader.setUniform(this.uIsReverseZDepth, renderParams.renderDefinition.getDepthDirection() == EDhApiDepthDirection.REVERSE_Z);
		this.shader.setUniform(this.uDepthIsZeroToPositiveOne, renderParams.renderDefinition.getDepthRange() == EDhApiDepthRange.ZERO_TO_POS_ONE);

		LWJGL.glUniform3f(this.uCoverageUv,
			map.getUvOffset(renderParams.exactCameraPosition.x),
			map.getUvOffset(renderParams.exactCameraPosition.z),
			1.0f / map.getMapWidthInBlocks());

		this.shader.setUniform(this.uCameraY, (float) renderParams.exactCameraPosition.y);
		this.shader.setUniform(this.uHeightMin, (float) map.getLevelMinY());
		this.shader.setUniform(this.uHeightRange, (float) map.getLevelHeight());
		this.shader.setUniform(this.uMaxSurfaceY, map.getMaxSurfaceY());
		this.shader.setUniform(this.uMaxDistance, (float) (Config.Client.Advanced.Graphics.Quality.lodChunkRenderDistanceRadius.get() * LodUtil.CHUNK_WIDTH));

		LWJGL.glUniform3f(this.uFogColor, this.fogColor.getRed() / 255.0f, this.fogColor.getGreen() / 255.0f, this.fogColor.getBlue() / 255.0f);
		LWJGL.glUniform3f(this.uSkyColor, this.skyColor.getRed() / 255.0f, this.skyColor.getGreen() / 255.0f, this.skyColor.getBlue() / 255.0f);
		this.shader.setUniform(this.uIntensity, this.intensity);
	}

	@Override
	protected void onRender(RenderParam renderParams)
	{
		GLMC.glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.frameBuffer);
		GLMC.disableScissorTest();
		GLMC.disableDepthTest();
		GLMC.disableBlend();

		GLMC.glActiveTexture(GL13.GL_TEXTURE0);
		GLMC.glBindTexture(GlDhMetaRenderer.INSTANCE.getActiveDepthTextureId());
		LWJGL.glUniform1i(this.uDhDepthTexture, 0);

		GLMC.glActiveTexture(GL13.GL_TEXTURE1);
		GLMC.glBindTexture(this.coverageTexture);
		LWJGL.glUniform1i(this.uCoverageTexture, 1);

		GLMC.glActiveTexture(GL13.GL_TEXTURE0);

		GlScreenQuad.INSTANCE.render();
	}

}
