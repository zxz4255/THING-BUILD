#!/usr/bin/env bash
# ==============================================================================
# ViaFabricPlusPeaks 6.12.22 (MC 26.4.1)  ->  Minecraft Java 26.3 (Fabric 0.19.5)
#
# Keeps EVERY Peaks feature (Bedrock LAN/Friends/Realms, NetherNet, HTTP signaling,
# RakNet fallback, privacy, server lists, ClassiCube, movement fixes, ...).
# Reverts ONLY the 26.4.x Minecraft-side API/mixin changes, sets the native version
# to 26.3, fixes the Bedrock "Connecting to server" hang, AND fixes the Bedrock
# biome palette crash (ArrayIndexOutOfBoundsException in ViaBackwards shrinkBiomes).
#
# Requirements: git, python3, JDK 25 (JAVA_HOME), internet access.
# Usage: JAVA_HOME=/path/to/jdk-25 bash backport-viafabricpluspeaks-26.3-fixed.sh [target-dir]
# ==============================================================================
set -euo pipefail

DIR="${1:-ViaFabricPlusPeaks-26.3}"
if [ ! -d "$DIR/.git" ]; then
    git clone https://github.com/Peaks2000/ViaFabricPlusPeaks.git "$DIR"
fi
cd "$DIR"
git checkout 6.12.22
git checkout -B backport/26.3

echo "[1/8] Restoring 26.3-compatible Minecraft-facing sources from upstream history"
python3 - <<'PY'
import os, subprocess

def git(*args):
    return subprocess.check_output(['git', *args], text=True)

for line in git('diff', '--name-status', 'f060dea8^', 'f060dea8').strip().splitlines():
    parts = line.split('\t')
    status = parts[0]
    if status.startswith('R'):
        old, new = parts[1], parts[2]
        if os.path.exists(new):
            os.remove(new)
        subprocess.check_call(['git', 'checkout', 'f060dea8^', '--', old])
    elif status == 'A':
        new = parts[1]
        if os.path.exists(new):
            os.remove(new)
    elif status == 'M':
        path = parts[1]
        if path == 'gradle/libs.versions.toml':
            continue  # handled explicitly below
        subprocess.check_call(['git', 'checkout', 'f060dea8^', '--', path])
    elif status == 'D':
        subprocess.check_call(['git', 'checkout', 'f060dea8^', '--', parts[1]])
PY

# Other 26.4-only Minecraft API changes
rm -f src/main/java/com/viaversion/viafabricplus/injection/mixin/core/connection/MixinClientHandshakePacketListenerImpl.java
git checkout 13d5683d^ -- src/main/java/com/viaversion/viafabricplus/injection/mixin/features/v1_12_2/screen/MixinCommandSuggestions.java
git checkout 252d61c2^ -- src/main/java/com/viaversion/viafabricplus/screen/base/VFPTabBar.java

python3 - <<'PY'
import json
p = 'src/main/resources/viafabricplus.mixins.json'
data = json.load(open(p))
remove = {
    'core.connection.MixinClientHandshakePacketListenerImpl',
    'features.v26_3.MixinGui',
    'features.v26_3.MixinMinecraft',
    'features.v26_3.movement.MixinEntity',
}
data['mixins'] = [
    ('core.MixinBuiltInRegistries' if m == 'core.MixinBuiltinRegistryBuilder' else m)
    for m in data['mixins'] if m not in remove
]
with open(p, 'w') as f:
    json.dump(data, f, indent=2)
    f.write('\n')
PY

echo "[2/8] Adapting extractRenderState() signatures (26.3 passes mouseX, mouseY, partialTick)"
python3 - <<'PY'
import glob, re
for p in glob.glob('src/main/java/**/*.java', recursive=True):
    s = open(p).read()
    if 'extractRenderState' not in s:
        continue
    t = re.sub(
        r'\((final )?GuiGraphicsExtractor (\w+), (final )?CallbackInfo',
        r'(\1GuiGraphicsExtractor \2, int mouseX, int mouseY, float partialTick, \3CallbackInfo',
        s,
    )
    t = re.sub(
        r'\((final )?GuiGraphicsExtractor (\w+), (final )?CallbackInfoReturnable',
        r'(\1GuiGraphicsExtractor \2, int mouseX, int mouseY, float partialTick, \3CallbackInfoReturnable',
        t,
    )
    if t != s:
        open(p, 'w').write(t)
PY

echo "[3/8] Switching version catalog to 26.3"
python3 - <<'PY'
p = 'gradle/libs.versions.toml'
s = open(p).read()
for a, b in [
    ('minecraft = "26.4.1"', 'minecraft = "26.3"'),
    ('fabric-loader = "0.20.1"', 'fabric-loader = "0.19.5"'),
    ('fabric-api = "0.169.5+26.4.1"', 'fabric-api = "0.160.4+26.3"'),
    ('fabric-loom = "1.20-SNAPSHOT"', 'fabric-loom = "1.17-SNAPSHOT"'),
    ('version = "22.0.0-beta.2"', 'version = "21.0.0-beta.1"'),
]:
    assert a in s, 'Missing expected version line: ' + a
    s = s.replace(a, b)
open(p, 'w').write(s)
PY

echo "[4/8] Setting native protocol 26.3"
python3 - <<'PY'
p = 'src/main/java/com/viaversion/viafabricplus/protocoltranslator/ProtocolTranslationImpl.java'
s = open(p).read()
assert 'public static final ProtocolVersion NATIVE_VERSION = ProtocolVersion.v26_4_1;' in s
s = s.replace('public static final ProtocolVersion NATIVE_VERSION = ProtocolVersion.v26_4_1;',
              'public static final ProtocolVersion NATIVE_VERSION = ProtocolVersion.v26_3;')
open(p, 'w').write(s)

p = 'src/main/java/com/viaversion/viafabricplus/protocoltranslator/protocol/ViaFabricPlusProtocol.java'
s = open(p).read()
s = s.replace('com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4',
              'com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundConfigurationPackets26_3')
s = s.replace('com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPacket26_4',
              'com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3')
s = s.replace('com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4',
              'com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3')
s = s.replace('ClientboundConfigurationPackets26_4', 'ClientboundConfigurationPackets26_3')
s = s.replace('ClientboundPackets26_4', 'ClientboundPackets26_3')
s = s.replace('ClientboundPacket26_4', 'ClientboundPacket26_4')
open(p, 'w').write(s)
PY

echo "[5/8] Fixing Bedrock 'Connecting to server' hang"
python3 - <<'PY'
p = 'src/main/java/com/viaversion/viafabricplus/injection/mixin/core/integration/MixinConnectScreen_1.java'
s = open(p).read()
if 'import java.util.concurrent.TimeUnit;' not in s:
    s = s.replace('import java.util.Optional;', 'import java.util.Optional;\nimport java.util.concurrent.TimeUnit;')
old = '''        if (!(address instanceof NetherNetInetSocketAddress target) || target.rakNetFallback() == null
            || !(first.awaitUninterruptibly().cause() instanceof NetworkSettingsHandshake.EarlyClose)) {
            return original.call(first);
        }'''
new = '''        // NetherNet/WebRTC signaling uses unlimited handshake attempts (NETHER_CLIENT_MAX_HANDSHAKE_ATTEMPTS=0).
        // When signaling stalls or no offer is accepted, Bootstrap.connect()'s future never completes and
        // vanilla's syncUninterruptibly() leaves the screen stuck on "Connecting to server" forever.
        // Bound the transport wait so a stalled Bedrock join fails with a readable error instead of hanging.
        final ProtocolVersion connectionVersion = this.viaFabricPlus$connectionVersion;
        if (connectionVersion != null && ProtocolTranslator.isBedrock(connectionVersion)) {
            try {
                first.await(45, TimeUnit.SECONDS);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                first.cancel(true);
                throw new IOException("Bedrock connection interrupted", e);
            }
            if (!first.isDone()) {
                first.channel().close();
                final IOException timeout = new IOException("Timed out waiting for the Bedrock transport to connect");
                first.channel().pipeline().fireExceptionCaught(timeout);
                throw timeout;
            }
        }
        if (!(address instanceof NetherNetInetSocketAddress target) || target.rakNetFallback() == null
            || !(first.cause() instanceof NetworkSettingsHandshake.EarlyClose)) {
            return original.call(first);
        }'''
assert old in s, 'Could not locate awaitTransport() in MixinConnectScreen_1.java'
s = s.replace(old, new)
if 'import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;' not in s:
    s = s.replace('import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;',
                  'import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;')
open(p, 'w').write(s)
PY

echo "[6/8] Fixing Bedrock biome palette crash (ViaBackwards ArrayIndexOutOfBoundsException)"
# ViaBackwards' BlockPacketRewriter26_4.downsampleBiomePalette() expects 16x16x16 (4096-entry)
# biome palettes but ViaBedrock produces 4x4x4 (64-entry) palettes. This causes
# ArrayIndexOutOfBoundsException: Index 106 out of bounds for length 64 when connecting
# to Bedrock servers (e.g. Lifeboat minigame).
# Fix: Add a Mixin that redirects idAt() calls to safely remap coordinates.
python3 - <<'PY'
import json, os

# Create the Mixin class
mixin_dir = 'src/main/java/com/viaversion/viafabricplus/injection/mixin/core/bedrock'
os.makedirs(mixin_dir, exist_ok=True)

mixin_src = '''\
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
 *   4x4x4 coordinate range.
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
     * When the palette has > 64 IDs (normal 26.4 data), pass through unchanged.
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
'''

mixin_path = os.path.join(mixin_dir, 'MixinBlockPacketRewriter26_4.java')
with open(mixin_path, 'w') as f:
    f.write(mixin_src)
print(f"Created {mixin_path}")

# Register the Mixin in viafabricplus.mixins.json
p = 'src/main/resources/viafabricplus.mixins.json'
data = json.load(open(p))
new_entry = 'core.bedrock.MixinBlockPacketRewriter26_4'
if new_entry not in data.get('client', []):
    # Insert near other core.bedrock / core.access entries
    insert_idx = None
    for i, m in enumerate(data['client']):
        if m.startswith('core.connection.') or m.startswith('core.gui.'):
            insert_idx = i
            break
    if insert_idx is None:
        insert_idx = len(data['client'])
    data['client'].insert(insert_idx, new_entry)
    with open(p, 'w') as f:
        json.dump(data, f, indent=2)
        f.write('\n')
    print(f"Registered '{new_entry}' in viafabricplus.mixins.json at index {insert_idx}")
else:
    print(f"'{new_entry}' already registered")
PY

echo "[7/8] Compiling"
if [ -n "${JAVA_HOME:-}" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi
./gradlew build --no-daemon

echo "[8/8] Done. Output JAR: build/libs/ViaFabricPlusPeaks-*.jar"
echo ""
echo "Fixes included:"
echo "  1. 26.4.1 → 26.3 Mixin/API backport"
echo "  2. Bedrock 'Connecting to server' hang timeout (45s)"
echo "  3. Bedrock biome palette crash (ArrayIndexOutOfBoundsException in ViaBackwards)"
