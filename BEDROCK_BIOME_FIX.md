# Bedrock Biome Palette Crash Fix

## Problem
When connecting to a Bedrock server (e.g. Lifeboat minigame) with ViaFabricPlusPeaks
6.12.21 (mc26.3), the game crashes with:

```
java.lang.ArrayIndexOutOfBoundsException: Index 106 out of bounds for length 64
  at com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl$ByteChunkData.get(DataPaletteImpl.java:360)
  at com.viaversion.viabackwards.protocol.v26_4to26_3.rewriter.BlockPacketRewriter26_4.shrinkBiomes(BlockPacketRewriter26_4.java:82)
```

The disconnect message is: "ViaBedrock encountered an error: Error ticking chunk tracker."

## Root Cause
Minecraft 26.4 changed biome storage from a 4×4×4 grid (64 entries per section) to a
16×16×16 grid (4096 entries per section). When connecting to Bedrock:

1. ViaBedrock translates Bedrock sub-chunks → Java 26.4 format
2. But the biome palette still only has 64 entries (Bedrock's 4×4×4 format)
3. ViaBackwards' `Protocol26_4To26_3` runs `downsampleBiomePalette()` to convert 26.4→26.3
4. This method calls `palette.idAt(index)` with indices 0..4095 (16×16×16 range)
5. The 64-entry buffer throws `ArrayIndexOutOfBoundsException` at index ≥ 64

## Fix
Added a SpongePowered Mixin (`MixinBlockPacketRewriter26_4`) that redirects
`DataPalette.idAt(int)` calls inside `downsampleBiomePalette()`:

- When palette size ≤ 64 (Bedrock's 4×4×4 format):
  Remaps the 16×16×16 coordinate to the actual 4×4×4 range:
  `x' = (x>>2)&3, z' = (z>>2)&3, y' = (y>>2)&3`
  Then reads via `idByIndex(x' + z'*4 + y'*16)` which is always in bounds.

- When palette size > 64 (normal 26.4 server data):
  Pass through unchanged — no performance impact.

- Last-resort exception handler returns biome ID 0 (plains) as fallback.

## Files Changed
- `src/main/java/com/viaversion/viafabricplus/injection/mixin/core/bedrock/MixinBlockPacketRewriter26_4.java` (NEW)
- `src/main/resources/viafabricplus.mixins.json` (added Mixin registration)

## Usage
Use the included `backport-viafabricpluspeaks-26.3.sh` script (updated to step [6/8])
or manually add the Mixin file and update mixins.json in your build.
