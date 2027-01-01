/*
 * This file is part of ViaFabricPlusPeaks.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.viaversion.viafabricplus;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.injection.ViaFabricPlusMixinPlugin;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import static org.junit.jupiter.api.Assertions.assertTrue;

final class MixinTargetAuditTest {

    @Test
    void allActiveMixinsTransformCleanlyAgainstMinecraft26_3() throws Exception {
        final ClassLoader cl = MixinTargetAuditTest.class.getClassLoader();
        final ViaFabricPlusMixinPlugin plugin = new ViaFabricPlusMixinPlugin();
        final JsonObject config;
        try (InputStream in = cl.getResourceAsStream("viafabricplus.mixins.json")) {
            config = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        final String pkgDot = config.get("package").getAsString();
        final String pkg = pkgDot.replace('.', '/');
        final List<String> mixinEntries = new ArrayList<>();
        for (String key : List.of("mixins", "client")) {
            final JsonArray arr = config.getAsJsonArray(key);
            if (arr != null) {
                for (JsonElement el : arr) {
                    mixinEntries.add(el.getAsString());
                }
            }
        }

        final Set<String> targets = new LinkedHashSet<>();
        for (String entry : mixinEntries) {
            final String mixinClassName = pkgDot + "." + entry;
            final String res = pkg + "/" + entry.replace('.', '/') + ".class";
            try (InputStream in = cl.getResourceAsStream(res)) {
                if (in == null) {
                    throw new AssertionError("Missing mixin class resource: " + res);
                }
                final ClassReader cr = new ClassReader(in);
                cr.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public AnnotationVisitor visitAnnotation(final String descriptor, final boolean visible) {
                        if ("Lorg/spongepowered/asm/mixin/Mixin;".equals(descriptor)) {
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public AnnotationVisitor visitArray(final String name) {
                                    if ("value".equals(name) || "targets".equals(name)) {
                                        return new AnnotationVisitor(Opcodes.ASM9) {
                                            @Override
                                            public void visit(final String n, final Object value) {
                                                final String targetName = value instanceof Type t
                                                    ? t.getClassName()
                                                    : ((String) value).replace('/', '.');
                                                if (plugin.shouldApplyMixin(targetName, mixinClassName)) {
                                                    targets.add(targetName);
                                                }
                                            }
                                        };
                                    }
                                    return null;
                                }
                            };
                        }
                        return null;
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
        }

        final List<String> failures = new ArrayList<>();
        for (String target : targets) {
            try {
                Class.forName(target, false, cl);
            } catch (Throwable t) {
                StringBuilder sb = new StringBuilder(target).append(": ").append(t);
                Throwable c = t.getCause();
                while (c != null) {
                    sb.append("\n  caused by: ").append(c);
                    c = c.getCause();
                }
                failures.add(sb.toString());
            }
        }
        assertTrue(failures.isEmpty(), "Mixin audit found " + failures.size() + " target failures out of " + targets.size() + " target classes:\n" + String.join("\n\n", failures));
    }
}
