# ViaFabricPlusPeaks 6.12.18 → Minecraft 26.3 Backport

All features of `Peaks2000/ViaFabricPlusPeaks` `6.12.18` (commit `e8d9359`) are preserved untouched, including:
- `com.viaversion:viaversion-common:5.13.3-20261223.133612-13`
- `com.viaversion:viabackwards-common:5.13.3-20261223.122212-5`
- `com.viaversion:viaaprilfools-common:4.3.1-20261219.142617-4`
- `net.raphimc:ViaBedrock` (`branch = "release/6.12.18"`)
- `net.raphimc:ViaLegacy` (`branch = "release/6.12.13"`)
- `dev.kastle.webrtc:webrtc-java-m152test:1.0.4-m152`
- All `6.12.18` features, `BedrockBridge`, `BedrockSkinBridge`, `PeaksManager`, `FeaturedServersScreen`, `ManualConnectScreen`, `JoinWithoutPack`, `VFP`, etc.

## Build (Requires JDK 25 & ≥ 4 GiB RAM)
```bash
./gradlew build
```
Output JAR: `build/libs/ViaFabricPlusPeaks-6.12.18+mc26.3.jar`

## MC 26.4.1 → 26.3 Adaptations Applied
1. `gradle/libs.versions.toml` & `gradle.properties`:
   - `minecraft = "26.3"`, `fabric-loader = "0.19.5"`, `fabric-api = "0.169.4+26.3"`, `modmenu = "21.0.3"`, `project_version = "6.12.18+mc26.3"`.
2. `ProtocolTranslationImpl.java`: `NATIVE_VERSION = ProtocolVersion.v26_3`.
3. `ViaFabricPlusProtocol.java`: switched base packet types to `ClientboundPacket26_3` / `ClientboundPackets26_3` / `ClientboundConfigurationPackets26_3` (kept `v26_4` & `v26_4_1` in `ITEM_TYPES` for connecting upward).
4. `viafabricplus.mixins.json`:
   - Removed 26.4-only `features.v26_4.MixinClientHandshakePacketListenerImpl`.
   - Replaced `core.MixinBuiltinRegistryBuilder` → `core.MixinBuiltInRegistries`.
   - Replaced `features.bedrock.chat.MixinClientSuggestionContext` → `features.bedrock.chat.MixinClientSuggestionProvider`.
5. `ClassicubeBlockSounds.java`: `BlockSoundSet` → `SoundType`.
6. `VFPDebugHudEntry.java` & `MixinDebugScreenEntries.java`: `ClientRegistries`/`DebugGroup` → `ID` + `lines.addToGroup`.
7. `core/connection/MixinMinecraft.java`: preserved `beginConnection` / `restore` logic, updated `initiateServerboundPlayConnection` target descriptor to `(Ljava/lang/String;ILnet/minecraft/network/protocol/login/ClientLoginPacketListener;)V`.
8. `features/b1_7/MixinHud.java` & `MixinServerSelectionList_OnlineServerEntry.java`: `GuiPipeline` → `RenderPipeline` descriptor; preserved `viaFabricPlus$effectiveVersion`, updated `pingIfNeeded` → `extractContent` and ping-bar offset `15`.
9. `features/v1_21_5/MixinClientPacketListener.java`: `SuggestionBox` → `ClientPacketListener.verifyCommand`.
10. `features/v1_4_2/MixinAbstractContainerScreen.java`: `SlotWidget` → `Slot`, `checkHotbarSwap` → `checkHotbarKeyPressed`.
11. `screen/base/VFPPopup.java`, `ProtocolSlot.java`, `BetaCraftServerListScreen.java`, `ClassiCubeServerListScreen.java`: `GuiPipeline` → `RenderPipelines.GUI_TEXTURED`, `DynamicTexture` registration, `Identifier` icon, and MC 26.3 `extractBackground` signature.
12. `util/bedrock/BedrockSkinBridge.java`: `TextureProvider2d` → `DynamicTexture` + `TextureManager.register(...)` (all Bedrock skin features preserved).

## Verification Performed
- Zero missing MC `26.3` classes across all Java imports, descriptor targets, and `viafabricplus.classtweaker` (checked against decompiled MC `26.3-Fabric-0.19.5`).
- Zero missing mixin files in `viafabricplus.mixins.json`.
- Note: Full Gradle compilation was not executed in the 1.9 GiB RAM sandbox (Gradle 9.9.2 Kotlin DSL exceeded container memory); run `./gradlew build` with JDK 25 on a machine with ≥ 4 GiB RAM (or GitHub Actions) to produce the final compiled `.jar`.
