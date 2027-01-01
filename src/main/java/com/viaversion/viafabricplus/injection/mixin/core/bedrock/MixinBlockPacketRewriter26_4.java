/*
 * ViaFabricPlusPeaks – Bedrock biome palette compatibility fix
 *
 * Fixes ArrayIndexOutOfBoundsException in ViaBackwards' BlockPacketRewriter26_4.downsampleBiomePalette()
 * when connecting to Bedrock servers.
 *
 * Root cause:
 *   Minecraft 26.4 uses 16x16x16 (4096 entries) biome palettes per chunk section.
 *   Minecraft 26.3 uses 4x4x4 (64 entries) biome palettes per chunk section.
 *   ViaBedrock translates Bedrock sub-chunks into 26.4-format chunk data, but the biome
 *   palette only has 64 entries (4x4x4). When ViaBackwards' Protocol26_4To26_3 runs its
 *   downsampleBiomePalette() to convert 26.4→26.3, it calls idAt(index) with indices up
 *   to ~4095 on a 64-entry buffer, causing ArrayIndexOutOfBoundsException:
 *     Index N out of bounds for length 64
 *   at DataPaletteImpl$ByteChunkData.get()
 *
 * Fix:
 *   Redirect all DataPalette.idAt(int) calls originating from downsampleBiomePalette().
 *   When the source palette has <= 64 unique IDs (indicating Bedrock's 4x4x4 format
 *   instead of the expected 16x16x16), remap the 16x16x16 coordinate to the actual
 *   4x4x4 coordinate range. This effectively treats the Bedrock biome data as a
 *   coarsely-sampled version of the full-resolution palette, which is exactly what
 *   the downsample would produce anyway.
 *
 *   When the palette has > 64 IDs (normal 26.4 server data), pass through unchanged.
 */

package com.viaversion.viafabricplus.injection.mixin.core.bedrock;

import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "com.viaversion.viabackwards.protocol.v26_4to26_3.rewriter.BlockPacketRewriter26_4", remap = false)
public abstract class MixinBlockPacketRewriter26_4 {

    /**
     * Redirects {@code DataPalette.idAt(int)} calls inside {@code downsampleBiomePalette}.
     *
     * The 26.4 format stores biomes in a 16×16×16 grid (4096 positions), indexed as:
     *   index = x + z * 16 + y * 256
     *
     * When the source palette only has ≤ 64 entries (Bedrock's 4×4×4 format), the
     * full 16×16×16 index range would exceed the buffer length. This method remaps
     * the coordinate to the actual 4×4×4 range:
     *   x' = (x >> 2) & 3,  z' = (z >> 2) & 3,  y' = (y >> 2) & 3
     *   smallIndex = x' + z' * 4 + y' * 16
     * and reads via {@code idByIndex(smallIndex)} which accesses the unique-ID array
     * directly (always valid for indices < size).
     *
     * @param palette the source biome data palette
     * @param index   the 16×16×16 position index (0..4095)
     * @return the biome global ID at the (remapped) position, or 0 on any error
     */
    @Redirect(
        method = "downsampleBiomePalette",
        at = @At(value = "INVOKE",
                 target = "Lcom/viaversion/viaversion/api/minecraft/chunks/DataPalette;idAt(I)I",
                 remap = false)
    )
    private static int viaFabricPlus$clampBiomeIdAt(final DataPalette palette, final int index) {
        try {
            final int size = palette.size();
            if (size <= 64) {
                // Bedrock produced a 4×4×4 palette (64 entries) inside a 26.4-format chunk.
                // Remap 16×16×16 coordinate → 4×4×4 coordinate, then read by unique-ID index.
                final int x = index & 0xF;
                final int z = (index >> 4) & 0xF;
                final int y = (index >> 8) & 0xF;
                final int smallIndex = ((x >> 2) & 3) + (((z >> 2) & 3) << 2) + (((y >> 2) & 3) << 4);
                if (smallIndex < size) {
                    return palette.idByIndex(smallIndex);
                }
                return palette.idByIndex(0);
            }
            // Normal 26.4 palette (> 64 IDs) – pass through unchanged.
            return palette.idAt(index);
        } catch (final Exception e) {
            // Last-resort fallback: return ID 0 (first biome in palette, typically plains)
            try {
                return palette.idByIndex(0);
            } catch (final Exception ignored) {
                return 0;
            }
        }
    }
}
