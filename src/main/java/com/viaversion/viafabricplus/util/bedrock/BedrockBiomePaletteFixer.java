/*
 * This file is part of ViaFabricPlus - https://github.com/ViaVersion/ViaFabricPlus
 * Copyright (C) 2021-2026 the original authors
 *                         - Florian Reuth <git@florianreuth.de>
 *                         - RK_01/RaphiMC
 * Copyright (C) 2023-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.viaversion.viafabricplus.util.bedrock;

import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;

public final class BedrockBiomePaletteFixer {

    public static final int QUART_BIOME_ENTRIES = 64;
    public static final int BLOCK_BIOME_ENTRIES = 4096;
    private static final int BLOCK_Y_STRIDE = 256;

    private BedrockBiomePaletteFixer() {
    }

    /**
     * Minecraft 26.4 expanded section biome palettes from 4x4x4 (64 entries, sizeBits=2,
     * index(0, 1, 0) == 16) to 16x16x16 (4096 entries, sizeBits=4, index(0, 1, 0) == 256).
     * ViaBedrock's ChunkTracker still emits pre-aggregated 4x4x4 (64-entry) biome palettes
     * while targeting 26.4 packets, which causes Protocol26_4To26_3's shrinkBiomes to index
     * out of bounds when a chunk section contains multiple biomes.
     */
    public static boolean isQuartBiomePalette(final DataPalette palette) {
        return palette != null && palette.index(0, 1, 0) < BLOCK_Y_STRIDE;
    }

    /**
     * Expands a 4x4x4 (64-entry) biome palette into a 16x16x16 (4096-entry) biome palette
     * if ChunkType26_4 ever serializes a ViaBedrock chunk section directly to a ByteBuf.
     */
    public static DataPaletteImpl expandQuartToBlockBiomes(final DataPalette quartPalette) {
        final int paletteSize = Math.max(1, quartPalette.size());
        final DataPaletteImpl expanded = new DataPaletteImpl(BLOCK_BIOME_ENTRIES, paletteSize);
        if (quartPalette.size() == 0) {
            expanded.addId(0);
            return expanded;
        }
        if (quartPalette.size() == 1) {
            expanded.addId(quartPalette.idByIndex(0));
            return expanded;
        }

        for (int y = 0; y < 16; y++) {
            final int qy = y >> 2;
            for (int z = 0; z < 16; z++) {
                final int qz = z >> 2;
                for (int x = 0; x < 16; x++) {
                    final int biomeId = quartPalette.idAt(quartPalette.index(x >> 2, qy, qz));
                    expanded.setIdAt(expanded.index(x, y, z), biomeId);
                }
            }
        }
        return expanded;
    }

}
