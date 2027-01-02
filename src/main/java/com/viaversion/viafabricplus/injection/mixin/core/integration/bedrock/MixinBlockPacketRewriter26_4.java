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

package com.viaversion.viafabricplus.injection.mixin.core.integration.bedrock;

import com.viaversion.viabackwards.protocol.v26_4to26_3.rewriter.BlockPacketRewriter26_4;
import com.viaversion.viafabricplus.util.bedrock.BedrockBiomePaletteFixer;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BlockPacketRewriter26_4.class, remap = false)
public abstract class MixinBlockPacketRewriter26_4 {

    @Inject(method = "shrinkBiomes", at = @At("HEAD"), cancellable = true)
    private static void viaFabricPlus$preserveQuartBiomePalette(final DataPalette palette, final CallbackInfoReturnable<DataPalette> cir) {
        if (BedrockBiomePaletteFixer.isQuartBiomePalette(palette)) {
            cir.setReturnValue(palette);
        }
    }

}
