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

import com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer;
import com.seibel.distanthorizons.common.render.openGl.glObject.shader.GlShaderProgram;
import com.seibel.distanthorizons.common.render.openGl.postProcessing.GlScreenQuad;
import com.seibel.distanthorizons.common.render.openGl.util.GlAbstractShaderRenderer;
import com.seibel.distanthorizons.common.wrappers.minecraft.MinecraftGLWrapper;
import com.seibel.distanthorizons.core.render.RenderParam;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import static com.seibel.distanthorizons.lwjgl.LWJGLServiceProvider.LWJGL;

/**
 * DistantEra: alpha blends the missing LOD fog texture onto DH's framebuffer.
 * Unlike DH's regular fog this is applied to every pixel,
 * including the ones DH didn't draw (the holes).
 */
public class GlDhMissingLodFogApplyShader extends GlAbstractShaderRenderer
{
	public static final GlDhMissingLodFogApplyShader INSTANCE = new GlDhMissingLodFogApplyShader();
	private static final MinecraftGLWrapper GLMC = MinecraftGLWrapper.INSTANCE;

	public int fogTexture = -1;
	public int readFramebuffer = -1;

	private int uFadeColorTextureUniform = -1;



	private GlDhMissingLodFogApplyShader() { }

	@Override
	public void onInit()
	{
		// the far fade's apply shader only outputs the texture, which is all that's needed here
		this.shader = new GlShaderProgram(
			"assets/distanthorizons/shaders/shared/gl/quad_apply.vert",
			"assets/distanthorizons/shaders/fade/gl/apply.frag",
			"vPosition"
		);
		this.uFadeColorTextureUniform = this.shader.getUniformLocation("uFadeColorTextureUniform");
	}

	@Override
	protected void onApplyUniforms(RenderParam renderParams)
	{
		GLMC.glActiveTexture(GL13.GL_TEXTURE0);
		GLMC.glBindTexture(this.fogTexture);
		LWJGL.glUniform1i(this.uFadeColorTextureUniform, 0);
	}

	@Override
	protected void onRender(RenderParam renderParams)
	{
		GLMC.enableBlend();
		LWJGL.glBlendEquation(GL14.GL_FUNC_ADD);
		// blend the color, keep the destination alpha as is (the far fade made it opaque)
		GLMC.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
		GLMC.disableDepthTest();

		GLMC.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.readFramebuffer);
		GLMC.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, GlDhMetaRenderer.INSTANCE.getActiveFramebufferId());

		GlScreenQuad.INSTANCE.render();

		GLMC.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
	}

}
