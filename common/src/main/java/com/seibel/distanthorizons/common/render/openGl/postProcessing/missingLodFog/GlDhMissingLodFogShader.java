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

import com.seibel.distanthorizons.common.render.openGl.glObject.shader.GlShaderProgram;
import com.seibel.distanthorizons.common.render.openGl.postProcessing.GlScreenQuad;
import com.seibel.distanthorizons.common.render.openGl.util.GlAbstractShaderRenderer;
import com.seibel.distanthorizons.common.wrappers.minecraft.MinecraftGLWrapper;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.render.RenderParam;
import com.seibel.distanthorizons.core.render.missingLodFog.MissingLodCoverageMap;
import com.seibel.distanthorizons.core.render.missingLodFog.MissingLodFogFrame;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import java.awt.*;

import static com.seibel.distanthorizons.lwjgl.LWJGLServiceProvider.LWJGL;

/**
 * DistantEra: draws the missing LOD fog into its own texture,
 * {@link GlDhMissingLodFogApplyShader} then blends it onto the target framebuffer. <br><br>
 *
 * Everything comes from the {@link MissingLodFogFrame} given to {@link #prepare},
 * the {@link RenderParam} passed to {@link #render} isn't used (it's null in shader pack mode).
 */
public class GlDhMissingLodFogShader extends GlAbstractShaderRenderer
{
	public static final GlDhMissingLodFogShader INSTANCE = new GlDhMissingLodFogShader();
	private static final MinecraftGLWrapper GLMC = MinecraftGLWrapper.INSTANCE;

	private int frameBuffer = -1;
	private int coverageTexture = -1;
	private int edgeTexture = -1;
	private int dhDepthTexture = -1;
	private boolean shaderPackMode = false;
	private int sceneDepthTexture = -1;
	private int sceneColorTexture = -1;

	private MissingLodFogFrame frame;
	private MissingLodCoverageMap coverageMap;

	private int uDhDepthTexture;
	private int uCoverageTexture;
	private int uEdgeTexture;
	private int uMvmProj;
	private int uInvMvmProj;
	private int uIsReverseZDepth;
	private int uDepthIsZeroToPositiveOne;
	private int uCoverageUv;
	private int uCameraY;
	private int uHeightMin;
	private int uHeightRange;
	private int uTransitionWidth;
	private int uFogColor;
	private int uSkyColor;
	private int uIntensity;
	private int uShaderPackMode;
	private int uSceneDepthTexture;
	private int uSceneColorTexture;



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
		this.uEdgeTexture = this.shader.tryGetUniformLocation("uEdgeTexture");
this.uMvmProj = this.shader.tryGetUniformLocation("uMvmProj");
		this.uInvMvmProj = this.shader.tryGetUniformLocation("uInvMvmProj");
		this.uIsReverseZDepth = this.shader.tryGetUniformLocation("uIsReverseZDepth");
		this.uDepthIsZeroToPositiveOne = this.shader.tryGetUniformLocation("uDepthIsZeroToPositiveOne");
		this.uCoverageUv = this.shader.tryGetUniformLocation("uCoverageUv");
		this.uCameraY = this.shader.tryGetUniformLocation("uCameraY");
		this.uHeightMin = this.shader.tryGetUniformLocation("uHeightMin");
		this.uHeightRange = this.shader.tryGetUniformLocation("uHeightRange");
		this.uTransitionWidth = this.shader.tryGetUniformLocation("uTransitionWidth");
this.uFogColor = this.shader.tryGetUniformLocation("uFogColor");
		this.uSkyColor = this.shader.tryGetUniformLocation("uSkyColor");
		this.uIntensity = this.shader.tryGetUniformLocation("uIntensity");
		this.uShaderPackMode = this.shader.tryGetUniformLocation("uShaderPackMode");
		this.uSceneDepthTexture = this.shader.tryGetUniformLocation("uSceneDepthTexture");
		this.uSceneColorTexture = this.shader.tryGetUniformLocation("uSceneColorTexture");
	}

	/**
	 * @param sceneDepthTexture only used in shader pack mode
	 * @param sceneColorTexture only used in shader pack mode
	 */
	public void prepare(
			MissingLodFogFrame frame, MissingLodCoverageMap coverageMap,
			int frameBuffer, int coverageTexture, int edgeTexture, int dhDepthTexture,
			boolean shaderPackMode, int sceneDepthTexture, int sceneColorTexture)
	{
		this.frame = frame;
		this.coverageMap = coverageMap;
		this.frameBuffer = frameBuffer;
		this.coverageTexture = coverageTexture;
		this.edgeTexture = edgeTexture;
		this.dhDepthTexture = dhDepthTexture;
		this.shaderPackMode = shaderPackMode;
		this.sceneDepthTexture = sceneDepthTexture;
		this.sceneColorTexture = sceneColorTexture;
	}

	@Override
	protected void onApplyUniforms(RenderParam unused)
	{
		MissingLodFogFrame frame = this.frame;
		MissingLodCoverageMap map = this.coverageMap;

		this.shader.setUniform(this.uMvmProj, frame.mvmProj);
		this.shader.setUniform(this.uInvMvmProj, frame.inverseMvmProj);
		this.shader.setUniform(this.uIsReverseZDepth, frame.isReverseZDepth);
		this.shader.setUniform(this.uDepthIsZeroToPositiveOne, frame.depthIsZeroToPositiveOne);

		LWJGL.glUniform3f(this.uCoverageUv,
			map.getUvOffset(frame.cameraX),
			map.getUvOffset(frame.cameraZ),
			1.0f / map.getMapWidthInBlocks());

		this.shader.setUniform(this.uCameraY, (float) frame.cameraY);
		this.shader.setUniform(this.uHeightMin, (float) map.getLevelMinY());
		this.shader.setUniform(this.uHeightRange, (float) map.getLevelHeight());
		this.shader.setUniform(this.uTransitionWidth, (float) Config.Client.Advanced.Graphics.Fog.MissingLodFog.transitionWidth.get());

		setColorUniform(this.uFogColor, frame.fogColor);
		setColorUniform(this.uSkyColor, frame.skyColor);
		this.shader.setUniform(this.uIntensity, frame.intensity);

		this.shader.setUniform(this.uShaderPackMode, this.shaderPackMode);
	}
	private static void setColorUniform(int location, Color color)
	{ LWJGL.glUniform3f(location, color.getRed() / 255.0f, color.getGreen() / 255.0f, color.getBlue() / 255.0f); }

	@Override
	protected void onRender(RenderParam unused)
	{
		GLMC.glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.frameBuffer);
		GLMC.disableScissorTest();
		GLMC.disableDepthTest();
		GLMC.disableBlend();

		GLMC.glActiveTexture(GL13.GL_TEXTURE0);
		GLMC.glBindTexture(this.dhDepthTexture);
		LWJGL.glUniform1i(this.uDhDepthTexture, 0);

		GLMC.glActiveTexture(GL13.GL_TEXTURE1);
		GLMC.glBindTexture(this.coverageTexture);
		LWJGL.glUniform1i(this.uCoverageTexture, 1);

		GLMC.glActiveTexture(GL13.GL_TEXTURE4);
		GLMC.glBindTexture(this.edgeTexture);
		LWJGL.glUniform1i(this.uEdgeTexture, 4);

		if (this.shaderPackMode)
		{
			GLMC.glActiveTexture(GL13.GL_TEXTURE2);
			GLMC.glBindTexture(this.sceneDepthTexture);
			LWJGL.glUniform1i(this.uSceneDepthTexture, 2);

			GLMC.glActiveTexture(GL13.GL_TEXTURE3);
			GLMC.glBindTexture(this.sceneColorTexture);
			LWJGL.glUniform1i(this.uSceneColorTexture, 3);
		}
		else
		{
			// unused, but samplers must not point at the same unit as another sampler type
			LWJGL.glUniform1i(this.uSceneDepthTexture, 2);
			LWJGL.glUniform1i(this.uSceneColorTexture, 3);
		}

		GLMC.glActiveTexture(GL13.GL_TEXTURE0);

		GlScreenQuad.INSTANCE.render();
	}

}
