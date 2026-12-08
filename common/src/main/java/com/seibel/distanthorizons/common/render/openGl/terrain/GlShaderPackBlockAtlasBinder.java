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

package com.seibel.distanthorizons.common.render.openGl.terrain;

import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.dependencyInjection.ModAccessorInjector;
import com.seibel.distanthorizons.core.wrapperInterfaces.modAccessor.IIrisAccessor;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import static com.seibel.distanthorizons.lwjgl.LWJGLServiceProvider.LWJGL;

/**
 * DistantEra: lets shader packs draw textured LODs. <br><br>
 *
 * With a shader pack, Iris draws the LODs with the pack's {@code dh_terrain}/{@code dh_water} programs,
 * which only receive the LOD's flat color, so textured LODs looked flat with every pack. <br>
 * The vertices already carry what's needed: {@code irisExtra.y} is the face's normal index and
 * {@code irisExtra.z | (irisExtra.w << 8)} the block texture tile id (0 = untextured),
 * {@code vPosition.xyz} the position in blocks used to repeat the texture per block. <br><br>
 *
 * If the active program declares these uniforms, they are set before each buffer is drawn:
 * <pre>
 * uniform sampler2D dhBlockAtlas;    // DH's block texture atlas (color ratios, 16x16 tiles, 256 tiles per row)
 * uniform int dhBlockAtlasEnabled;   // 1 when the atlas is bound, 0 otherwise (textured LODs off, original DH)
 * </pre>
 * A pack without them keeps drawing the flat color (the vertex color is the texture's average color),
 * so nothing changes for other packs.
 */
public class GlShaderPackBlockAtlasBinder
{
	public static final String ATLAS_UNIFORM = "dhBlockAtlas";
	public static final String ENABLED_UNIFORM = "dhBlockAtlasEnabled";

	private static final IIrisAccessor IRIS_ACCESSOR = ModAccessorInjector.INSTANCE.get(IIrisAccessor.class);

	/** the last texture unit, Iris assigns the pack's samplers from the lowest units */
	private static int textureUnit = -1;

	private static int lastProgram = -1;
	private static int atlasLocation = -1;
	private static int enabledLocation = -1;



	private GlShaderPackBlockAtlasBinder() { }



	/** Program ids can be reused after Iris reloads its pipeline, look the uniforms up again every frame. */
	public static void onFrameStart() { lastProgram = -1; }

	/**
	 * Called right after Iris bound its program for the next buffer
	 * ({@code DhApiBeforeBufferRenderEvent}), on the render thread.
	 */
	public static void bindForActiveProgram()
	{
		if (IRIS_ACCESSOR == null
			|| !IRIS_ACCESSOR.isShaderPackInUse())
		{
			return;
		}

		int program = LWJGL.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		if (program == 0)
		{
			return;
		}
		if (program != lastProgram)
		{
			lastProgram = program;
			atlasLocation = LWJGL.glGetUniformLocation(program, ATLAS_UNIFORM);
			enabledLocation = LWJGL.glGetUniformLocation(program, ENABLED_UNIFORM);
		}
		if (atlasLocation == -1 && enabledLocation == -1)
		{
			// this pack doesn't read the atlas
			return;
		}

		int atlasTexture = GlBlockTextureAtlas.INSTANCE.getTextureId();
		boolean enabled = Config.Client.Advanced.Graphics.Texture.enableTexturedLods.get()
			&& atlasTexture != 0
			&& atlasLocation != -1;

		if (enabled)
		{
			if (textureUnit == -1)
			{
				textureUnit = LWJGL.glGetInteger(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) - 1;
			}

			int previousActiveTexture = LWJGL.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
			LWJGL.glActiveTexture(GL13.GL_TEXTURE0 + textureUnit);
			// the atlas has its own nearest/mipmap filtering, a sampler object would override it
			LWJGL.glBindSampler(textureUnit, 0);
			LWJGL.glBindTexture(GL11.GL_TEXTURE_2D, atlasTexture);
			LWJGL.glActiveTexture(previousActiveTexture);

			LWJGL.glUniform1i(atlasLocation, textureUnit);
		}

		if (enabledLocation != -1)
		{
			LWJGL.glUniform1i(enabledLocation, enabled ? 1 : 0);
		}
	}

}
