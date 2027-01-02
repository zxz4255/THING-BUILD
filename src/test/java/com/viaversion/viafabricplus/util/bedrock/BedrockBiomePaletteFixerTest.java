/*
 * This file is part of ViaFabricPlus - https://github.com/ViaVersion/ViaFabricPlus
 * Copyright (C) 2021-2026 the original authors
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

import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockBiomePaletteFixerTest {

    @Test
    void detectsQuartVersusBlockBiomePalettes() {
        final DataPaletteImpl quart = new DataPaletteImpl(BedrockBiomePaletteFixer.QUART_BIOME_ENTRIES);
        final DataPaletteImpl block = new DataPaletteImpl(BedrockBiomePaletteFixer.BLOCK_BIOME_ENTRIES);

        assertTrue(BedrockBiomePaletteFixer.isQuartBiomePalette(quart));
        assertFalse(BedrockBiomePaletteFixer.isQuartBiomePalette(block));
    }

    @Test
    void expandsMultiBiomeQuartPaletteToBlockResolution() {
        final DataPaletteImpl quart = new DataPaletteImpl(BedrockBiomePaletteFixer.QUART_BIOME_ENTRIES);
        for (int y = 0; y < 4; y++) {
            for (int z = 0; z < 4; z++) {
                for (int x = 0; x < 4; x++) {
                    quart.setIdAt(quart.index(x, y, z), (y << 4) | (z << 2) | x);
                }
            }
        }

        final DataPaletteImpl expanded = BedrockBiomePaletteFixer.expandQuartToBlockBiomes(quart);
        assertFalse(BedrockBiomePaletteFixer.isQuartBiomePalette(expanded));
        assertEquals(64, expanded.size());

        for (int y = 0; y < 4; y++) {
            for (int z = 0; z < 4; z++) {
                for (int x = 0; x < 4; x++) {
                    final int expected = (y << 4) | (z << 2) | x;
                    final int sampleId = expanded.idAt(expanded.index((x << 2) | 2, (y << 2) | 2, (z << 2) | 2));
                    assertEquals(expected, sampleId);
                }
            }
        }
    }

}
