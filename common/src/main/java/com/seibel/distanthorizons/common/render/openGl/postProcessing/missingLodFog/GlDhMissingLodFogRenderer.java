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
import com.seibel.distanthorizons.common.render.openGl.glObject.GLState;
import com.seibel.distanthorizons.common.wrappers.minecraft.MinecraftGLWrapper;
import com.seibel.distanthorizons.core.dependencyInjection.SingletonInjector;
import com.seibel.distanthorizons.core.render.missingLodFog.IDhMissingLodFogRenderer;
import com.seibel.distanthorizons.core.render.missingLodFog.MissingLodCoverageMap;
import com.seibel.distanthorizons.core.render.missingLodFog.MissingLodEdgeMap;
import com.seibel.distanthorizons.core.render.missingLodFog.MissingLodFogFrame;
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
 * {@link GlDhMissingLodFogApplyShader} - blends that texture onto DH's framebuffer,
 * or onto Minecraft's after the shader pack's final pass when one is in use. <br>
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
	/** edge distance for each direction, see {@link MissingLodEdgeMap} */
	private int edgeTexture = -1;
	/** copy of the shader pack's final image, only used with a shader pack */
	private int sceneColorTexture = -1;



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

		this.fogTexture = createColorTexture(width, height);
		LWJGL.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, this.fogTexture, 0);
	}

	/** RGBA8, linear filtering, no mipmaps, leaves the texture bound */
	private static int createColorTexture(int width, int height)
	{
		int texture = GLMC.glGenTextures();
		GLMC.glBindTexture(texture);
		LWJGL.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
		return texture;
	}

	private void deleteSceneColorTexture()
	{
		if (this.sceneColorTexture != -1)
		{
			GLMC.glDeleteTextures(this.sceneColorTexture);
			this.sceneColorTexture = -1;
		}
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

	private void createEdgeTexture()
	{
		this.edgeTexture = GLMC.glGenTextures();
		GLMC.glBindTexture(this.edgeTexture);
		LWJGL.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R32F, MissingLodEdgeMap.SECTOR_COUNT, 1, 0, GL11.GL_RED, GL11.GL_FLOAT, (ByteBuffer) null);
		// linear filtering blends neighboring directions, the angle wraps around
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
		LWJGL.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
	}

	private void uploadCoverage(MissingLodCoverageMap coverageMap)
	{ this.uploadTexture(this.coverageTexture, MissingLodCoverageMap.SIZE, MissingLodCoverageMap.SIZE, GL30.GL_RG, GL11.GL_UNSIGNED_SHORT, coverageMap.getTextureData()); }

	private void uploadEdges(MissingLodEdgeMap edgeMap)
	{ this.uploadTexture(this.edgeTexture, MissingLodEdgeMap.SECTOR_COUNT, 1, GL11.GL_RED, GL11.GL_FLOAT, edgeMap.getTextureData()); }

	private void uploadTexture(int texture, int width, int height, int format, int type, ByteBuffer data)
	{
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

			GLMC.glBindTexture(texture);
			LWJGL.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, width, height, format, type, data);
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
	public void render(MissingLodFogFrame frame, MissingLodCoverageMap coverageMap, MissingLodEdgeMap edgeMap)
	{
		try (GLState state = new GLState())
		{
			int width = MC_RENDER.getTargetFramebufferViewportWidth();
			int height = MC_RENDER.getTargetFramebufferViewportHeight();
			this.prepareTextures(coverageMap, edgeMap, width, height, false);

			GlDhMissingLodFogShader.INSTANCE.prepare(frame, coverageMap,
				this.fogFramebuffer, this.coverageTexture, this.edgeTexture, GlDhMetaRenderer.INSTANCE.getActiveDepthTextureId(),
				false, -1, -1);
			GlDhMissingLodFogShader.INSTANCE.render(null);

			this.applyFog(GlDhMetaRenderer.INSTANCE.getActiveFramebufferId());
		}
	}

	@Override
	public void renderOverShaderPack(MissingLodFogFrame frame, MissingLodCoverageMap coverageMap, MissingLodEdgeMap edgeMap,
			int targetFramebufferId, int sceneDepthTextureId, int width, int height)
	{
		int dhDepthTexture = GlDhMetaRenderer.INSTANCE.getActiveDepthTextureId();
		if (dhDepthTexture == -1
			|| width <= 0 || height <= 0)
		{
			return;
		}

		try (GLState state = new GLState())
		{
			this.prepareTextures(coverageMap, edgeMap, width, height, true);

			// the pass reads the shader pack's image (for its sky color) while drawing onto it,
			// so it reads a copy
			GLMC.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, targetFramebufferId);
			GLMC.glBindTexture(this.sceneColorTexture);
			LWJGL.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
			GLMC.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);

			GlDhMissingLodFogShader.INSTANCE.prepare(frame, coverageMap,
				this.fogFramebuffer, this.coverageTexture, this.edgeTexture, dhDepthTexture,
				true, sceneDepthTextureId, this.sceneColorTexture);
			GlDhMissingLodFogShader.INSTANCE.render(null);

			this.applyFog(targetFramebufferId);
		}
	}

	private void prepareTextures(MissingLodCoverageMap coverageMap, MissingLodEdgeMap edgeMap, int width, int height, boolean needsSceneColor)
	{
		if (this.width != width || this.height != height)
		{
			this.width = width;
			this.height = height;
			this.createFramebuffer(width, height);
			this.deleteSceneColorTexture();
		}

		if (needsSceneColor && this.sceneColorTexture == -1)
		{
			this.sceneColorTexture = createColorTexture(width, height);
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

		boolean newEdgeTexture = false;
		if (this.edgeTexture == -1)
		{
			this.createEdgeTexture();
			newEdgeTexture = true;
		}
		if (edgeMap.consumeTextureDirty() || newEdgeTexture)
		{
			this.uploadEdges(edgeMap);
		}
	}

	private void applyFog(int targetFramebufferId)
	{
		GlDhMissingLodFogApplyShader.INSTANCE.fogTexture = this.fogTexture;
		GlDhMissingLodFogApplyShader.INSTANCE.readFramebuffer = this.fogFramebuffer;
		GlDhMissingLodFogApplyShader.INSTANCE.targetFramebuffer = targetFramebufferId;
		GlDhMissingLodFogApplyShader.INSTANCE.render(null);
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
		if (this.edgeTexture != -1)
		{
			GLMC.glDeleteTextures(this.edgeTexture);
			this.edgeTexture = -1;
		}
		this.deleteSceneColorTexture();
		this.width = -1;
		this.height = -1;
	}

	//endregion

}
