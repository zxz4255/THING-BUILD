/*
 * This file is part of ViaFabricPlus - https://github.com/ViaVersion/ViaFabricPlus
 * Copyright (C) 2021-2026 the original authors
 * Copyright (C) 2023-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.viaversion.viafabricplus.util.bedrock;

import com.sun.net.httpserver.HttpServer;
import com.viaversion.viafabricplus.protocoltranslator.ProtocolTranslator;
import com.viaversion.viafabricplus.settings.impl.BedrockSettings;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.protocol.version.VersionType;
import com.viaversion.viaversion.protocol.SpecialProtocolVersion;
import dev.kastle.netty.channel.nethernet.config.NetherNetAddress;
import java.io.OutputStream;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.raphimc.viabedrock.api.BedrockProtocolVersion;
import com.viaversion.viafabricplus.injection.access.core.bedrock.IServerAddress;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockConnectionRegressionTest {

    @Test
    void canonicalizesForeignClassLoaderPublicBedrockWithoutCollapsingCompatibilityRoute() {
        final ProtocolVersion compatibility = CompatibilityViaBedrockRuntime.isolatedRouteVersion();
        assertTrue(CompatibilityViaBedrockRuntime.isCompatibility(compatibility));
        assertTrue(CompatibilityViaBedrockRuntime.isBedrock(compatibility));
        assertFalse(CompatibilityViaBedrockRuntime.isPublicBedrock(compatibility));
        assertSame(compatibility, BedrockProtocolCompatibility.canonicalize(compatibility));

        final ProtocolVersion duplicatePublicBedrock = new SpecialProtocolVersion(
            BedrockProtocolVersion.BEDROCK_LATEST.getVersion(),
            BedrockProtocolVersion.BEDROCK_LATEST.getName(),
            ((SpecialProtocolVersion) BedrockProtocolVersion.BEDROCK_LATEST).getDelegate()
        );
        ProtocolVersion.register(duplicatePublicBedrock);
        try {
            assertSame(duplicatePublicBedrock, ProtocolVersion.getProtocol(
                VersionType.SPECIAL, BedrockProtocolVersion.BEDROCK_LATEST.getVersion()));
            assertTrue(CompatibilityViaBedrockRuntime.isPublicBedrock(duplicatePublicBedrock));
            assertTrue(CompatibilityViaBedrockRuntime.isBedrock(duplicatePublicBedrock));
            assertFalse(CompatibilityViaBedrockRuntime.isCompatibility(duplicatePublicBedrock));

            assertSame(BedrockProtocolVersion.BEDROCK_LATEST, BedrockProtocolCompatibility.canonicalize(duplicatePublicBedrock));
            assertSame(compatibility, BedrockProtocolCompatibility.canonicalize(compatibility));

            assertSame(
                BedrockProtocolVersion.BEDROCK_LATEST,
                BedrockProtocolCompatibility.routeForConnection(duplicatePublicBedrock, BedrockProtocolCompatibility.CURRENT_PROTOCOL)
            );
            assertSame(compatibility, BedrockProtocolCompatibility.routeForConnection(compatibility, BedrockProtocolCompatibility.UNKNOWN_PROTOCOL));
        } finally {
            ProtocolVersion.register(BedrockProtocolVersion.BEDROCK_LATEST);
            try {
                final var listField = ProtocolVersion.class.getDeclaredField("VERSION_LIST");
                listField.setAccessible(true);
                ((java.util.List<?>) listField.get(null)).remove(duplicatePublicBedrock);
            } catch (final ReflectiveOperationException ignored) {
            }
        }
    }

    @Test
    void resolveConnectAddressNormalizesOmittedDefaultPortForDirectStartConnecting() {
        final ServerAddress omittedPort = ServerAddress.parseString("play.example.org");
        assertEquals(25565, omittedPort.getPort());

        final ServerAddress normalized = BedrockSettings.resolveConnectAddress(
            omittedPort, null, null, BedrockProtocolVersion.BEDROCK_LATEST);
        assertEquals("play.example.org", normalized.getHost());
        assertEquals(19132, normalized.getPort());

        final ServerAddress javaUnchanged = BedrockSettings.resolveConnectAddress(
            omittedPort, null, null, ProtocolVersion.v1_21_4);
        assertEquals(25565, javaUnchanged.getPort());

        final IServerAddress marker = (IServerAddress) Proxy.newProxyInstance(
            IServerAddress.class.getClassLoader(),
            new Class<?>[]{IServerAddress.class},
            (proxy, method, args) -> "viaFabricPlus$hasNetherNet".equals(method.getName()) ? Boolean.TRUE : null
        );
        assertTrue(marker.viaFabricPlus$hasNetherNet());
    }

    @Test
    void netherNetAddressesStayResolvedAndPreserveUnresolvedHostnames() {
        final NetherNetInetSocketAddress xboxAddress = new NetherNetInetSocketAddress(new NetherNetAddress(987654321L));
        assertFalse(xboxAddress.isUnresolved());
        assertEquals(0, xboxAddress.getPort());
        assertEquals("987654321.nethernet.viafabricplus.localhost", xboxAddress.getHostString());

        final InetSocketAddress unresolvedFallback = InetSocketAddress.createUnresolved("127.0.0.1", 19132);
        final NetherNetInetSocketAddress httpAddress = new NetherNetInetSocketAddress(
            unresolvedFallback,
            URI.create("https://127.0.0.1:19132/v1/join"),
            true
        );
        assertFalse(httpAddress.isUnresolved());
        assertEquals("127.0.0.1", httpAddress.getHostString());
        assertEquals(19132, httpAddress.getPort());
        assertSame(unresolvedFallback, httpAddress.rakNetFallback());
    }

    @Test
    void httpSignalingRejectsNonJsonHtmlResponsesAndHandlesScopedIpv6Hosts() throws Exception {
        try (ServerSocket htmlServer = new ServerSocket(0, 4, java.net.InetAddress.getLoopbackAddress())) {
            Thread.ofPlatform().daemon().start(() -> {
                while (!htmlServer.isClosed()) {
                    try (Socket socket = htmlServer.accept()) {
                        socket.setSoTimeout(2_000);
                        final var input = socket.getInputStream();
                        if (input.read() == 'G') {
                            int state = 0;
                            final byte[] ending = {'\r', '\n', '\r', '\n'};
                            while (state < ending.length) {
                                final int next = input.read();
                                if (next < 0) break;
                                state = next == ending[state] ? state + 1 : 0;
                            }
                        }
                        final String html = "<!doctype html><html><body>nginx</body></html>";
                        socket.getOutputStream().write((
                            "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: "
                                + html.length() + "\r\nConnection: close\r\n\r\n" + html
                        ).getBytes(StandardCharsets.US_ASCII));
                    } catch (final java.io.IOException ignored) {
                    }
                }
            });
            final InetSocketAddress address = new InetSocketAddress(htmlServer.getInetAddress(), htmlServer.getLocalPort());
            assertNull(BedrockHttpSignaling.probe(address));
            assertNull(BedrockHttpSignaling.serverEndpoint(address, BedrockTransport.AUTO));
        }

        final InetSocketAddress scopedIpv6 = InetSocketAddress.createUnresolved("fe80::1%eth0", 19132);
        assertDoesNotThrow(() -> BedrockHttpSignaling.probe(scopedIpv6));

        final HttpServer emptyJoin = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        emptyJoin.createContext("/v1/join", exchange -> {
            try (exchange) {
                exchange.getRequestBody().transferTo(OutputStream.nullOutputStream());
                exchange.sendResponseHeaders(204, -1);
            }
        });
        emptyJoin.start();
        emptyJoin.stop(0);
    }

    @Test
    void resolutionVersionScopeIsThreadLocalAndRestoresCleanly() throws InterruptedException {
        final AtomicReference<ProtocolVersion> otherThreadSeen = new AtomicReference<>();
        final ProtocolVersion result = ProtocolTranslator.withResolutionVersion(BedrockProtocolVersion.BEDROCK_LATEST, () -> {
            final Thread background = new Thread(() -> otherThreadSeen.set(ProtocolTranslator.getResolutionVersion()));
            background.start();
            try {
                background.join();
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return ProtocolTranslator.getResolutionVersion();
        });

        assertSame(BedrockProtocolVersion.BEDROCK_LATEST, result);
        assertFalse(CompatibilityViaBedrockRuntime.isBedrock(otherThreadSeen.get()));
    }
}
