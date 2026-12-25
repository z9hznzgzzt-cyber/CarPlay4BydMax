# Credits and License Notices

`CarPlay4BydMax` (`com.bydmax.carplay`) is licensed under the **GNU General Public License v3.0** (`LICENSE`).

This repository **does not** import any UI code from `DiAuto` (AGPL-3.0), nor the `:automotive`, `:home`, `:maphost`, or `site/` directories from upstream projects.

## Upstream Projects

### xcertplay — `shilapi/xcertplay` (1.4.2)
- Repository: <https://github.com/shilapi/xcertplay>
- License: GNU GPL-3.0
- Contributions used:
  - Scoped `VpnService` isolation fix (`addAllowedApplication(packageName)`, PR #37) verified in `CarPlayVpnService.kt` so wired CarPlay does not hijack the head unit's internet connectivity.
  - Runtime MFi authentication reference (`LocalMfiAuthenticationClient` `.p7b`/`.pk8` loader, `RemoteMfiAuthenticationClient`, CH341/Linux I2C transport architecture).

### DiPlay — `shihabal3amri/DiPlay` (0.2.23)
- Repository: <https://github.com/shihabal3amri/DiPlay>
- License (core engine `:shared`): GNU GPL-3.0 (derived from `shilapi/xcertplay`)
- Contributions used:
  - Core `:shared` CarPlay/AirPlay/iAP2/NCM/ADB/audio/video/BYD engine module (`shared/`).
  - Multi-generation BYD cluster/HUD and steering-wheel control drivers (`BydDiLink3ClusterOutput`, `BydAmapAdapter`, `BydDiLink3ClusterMode`, `DiLink3ClusterModeSession`, `BydClusterBridge`, `BydClusterNaviMode`, `BydOutputSettings`, `DiLink51Firmware`).
  - No `DiAuto` (AGPL-3.0) UI files (`DiPlayActivity.kt`, `site/`, etc.) are imported.

## Third-Party Components Retained Inside `:shared`

- **SpeexDSP 1.2.1** (Xiph.org Foundation) — BSD 3-clause license; notice preserved in `shared/src/main/jni/speexdsp/COPYING` and `shared/src/main/jni/speexdsp/README.md`.
- **Concentus** (Logan Stromberg / Xiph.Org / Skype / Microsoft) — Opus BSD-style license; notice preserved in `shared/src/main/java/org/concentus/LICENSE` and `shared/src/main/java/org/concentus/README.md`.
- **BYDMate HUD maneuver icons** (Copyright AndyShaman, <https://github.com/AndyShaman/BYDMate>) — PolyForm Noncommercial 1.0.0; notices preserved in `shared/BYD_HUD_ICONS_NOTICE.md`, `shared/src/main/assets/byd-hud-icons/LICENSE-BYDMate.txt`, and `shared/src/main/assets/byd-hud-icons/NOTICE.txt`.
- **Bouncy Castle** (`bcprov-jdk18on`) — Bouncy Castle (MIT-style) license.
- **JmDNS** — Apache License 2.0.
- **AndroidX / Jetpack Compose / Kotlin** — Apache License 2.0.
- **JUnit / Robolectric** — Eclipse Public License 1.0 / MIT (test dependencies only).

## Trademarks

CarPlay is a trademark of Apple Inc. BYD and DiLink are trademarks of BYD Auto Co., Ltd. No affiliation with or endorsement by Apple Inc. or BYD is implied.
