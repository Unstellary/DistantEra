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

import com.seibel.distanthorizons.common.render.openGl.glObject.GLState;
import com.seibel.distanthorizons.common.wrappers.minecraft.MinecraftGLWrapper;
import com.seibel.distanthorizons.core.dependencyInjection.SingletonInjector;
import com.seibel.distanthorizons.core.render.RenderParam;
import com.seibel.distanthorizons.core.render.missingLodFog.IDhMissingLodFogRenderer;
import com.seibel.distanthorizons.core.render.missingLodFog.MissingLodCoverageMap;
import com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IMinecraftRenderWrapper;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;

import java.awt.*;
import java.nio.ByteBuffer;

import static com.seibel.distanthorizons.lwjgl.LWJGLServiceProvider.LWJGL;

/**
 * DistantEra: OpenGL implementation of the missing LOD fog. <br><br>
 *
 * {@link GlDhMissingLodFogShader} - draws the fog into a texture. <br>
 * {@link GlDhMissingLodFogApplyShader} - blends that texture onto DH's framebuffer. <br>
 */
public class GlDhMissingLodFogRenderer implements IDhMissingLodFogRenderer
{
	public static final GlDhMissingLodFogRenderer INSTANCE = new GlDhMissingLodFogRenderer();

	private static final IMinecraftRenderWrapper MC_RENDER = SingletonInjector.INSTANCE.get(IMinecraftRenderWrapper.class);
	private static final MinecraftGLWrapper GLMC = MinecraftGLWrapper.INSTANCE;

	private int width = -1;
	private int height = -1;
	private int fogFramebuffer = -1;
	private int fogTexture = -1;
	private int coverageTexture = -1;



	private GlDhMissingLodFogRenderer() { }



	//=======//
	// setup //
	//=======//
	//region

	private void createFramebuffer(int width, int height)
	{
		if (this.fogFramebuffer != -1)
		{
			LWJGL.glDeleteFramebuffers(this.fogFramebuffer);
			this.fogFramebuffer = -1;
		}
		if (this.fogTexture != -1)
		{
			GLMC.glDeleteTextures(this.fogTexture);
			this.fogTexture = -1;
		}

		this.fogFramebuffer = LWJGL.glGenFramebuffers();
		GLMC.glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.fogFramebuffer);

		this.fogTexture = GLMC.glGenTextures();
		GLMC.glBindTexture(this.fogTexture);
		LWJGL.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
		LWJGL.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, this.fogTexture, 0);
	}

	private void createCoverageTexture()
	{
		int size = MissingLodCoverageMap.SIZE;

		this.coverageTexture = GLMC.glGenTextures();
		GLMC.glBindTexture(this.coverageTexture);
		LWJGL.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RG16, size, size, 0, GL30.GL_RG, GL11.GL_UNSIGNED_SHORT, (ByteBuffer) null);
		// linear filtering gives soft edges for free,
		// repeat lets the map be addressed with world coordinates (toroidal)
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
	}

	private void uploadCoverage(MissingLodCoverageMap coverageMap)
	{
		int size = MissingLodCoverageMap.SIZE;

		// Minecraft changes the unpack state when uploading its own textures,
		// make sure our data is read tightly packed and restore everything afterward
		int prevUnpackBuffer = LWJGL.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
		int prevRowLength = LWJGL.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
		int prevSkipPixels = LWJGL.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
		int prevSkipRows = LWJGL.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
		int prevAlignment = LWJGL.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
		try
		{
			if (prevUnpackBuffer != 0)
			{
				LWJGL.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
			}
			LWJGL.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
			LWJGL.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
			LWJGL.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
			LWJGL.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);

			GLMC.glBindTexture(this.coverageTexture);
			LWJGL.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, size, size, GL30.GL_RG, GL11.GL_UNSIGNED_SHORT, coverageMap.getTextureData());
		}
		finally
		{
			LWJGL.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, prevRowLength);
			LWJGL.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, prevSkipPixels);
			LWJGL.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, prevSkipRows);
			LWJGL.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, prevAlignment);
			if (prevUnpackBuffer != 0)
			{
				LWJGL.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, prevUnpackBuffer);
			}
		}
	}

	//endregion



	//========//
	// render //
	//========//
	//region

	@Override
	public void render(RenderParam renderParams, MissingLodCoverageMap coverageMap, Color fogColor, Color skyColor, float intensity)
	{
		try (GLState state = new GLState())
		{
			int width = MC_RENDER.getTargetFramebufferViewportWidth();
			int height = MC_RENDER.getTargetFramebufferViewportHeight();
			if (this.width != width || this.height != height)
			{
				this.width = width;
				this.height = height;
				this.createFramebuffer(width, height);
			}

			boolean newTexture = false;
			if (this.coverageTexture == -1)
			{
				this.createCoverageTexture();
				newTexture = true;
			}
			if (coverageMap.consumeTextureDirty() || newTexture)
			{
				this.uploadCoverage(coverageMap);
			}

			GlDhMissingLodFogShader.INSTANCE.frameBuffer = this.fogFramebuffer;
			GlDhMissingLodFogShader.INSTANCE.coverageTexture = this.coverageTexture;
			GlDhMissingLodFogShader.INSTANCE.prepare(renderParams, coverageMap, fogColor, skyColor, intensity);
			GlDhMissingLodFogShader.INSTANCE.render(renderParams);

			GlDhMissingLodFogApplyShader.INSTANCE.fogTexture = this.fogTexture;
			GlDhMissingLodFogApplyShader.INSTANCE.readFramebuffer = this.fogFramebuffer;
			GlDhMissingLodFogApplyShader.INSTANCE.render(renderParams);
		}
	}

	@Override
	public void free()
	{
		GlDhMissingLodFogShader.INSTANCE.free();
		GlDhMissingLodFogApplyShader.INSTANCE.free();

		if (this.fogFramebuffer != -1)
		{
			LWJGL.glDeleteFramebuffers(this.fogFramebuffer);
			this.fogFramebuffer = -1;
		}
		if (this.fogTexture != -1)
		{
			GLMC.glDeleteTextures(this.fogTexture);
			this.fogTexture = -1;
		}
		if (this.coverageTexture != -1)
		{
			GLMC.glDeleteTextures(this.coverageTexture);
			this.coverageTexture = -1;
		}
		this.width = -1;
		this.height = -1;
	}

	//endregion

}
