<div align="center">

<img src=".github/readme/crest.svg" alt="ForeverGo crest" width="160">

# ForeverGo

**World of Warcraft: Forever with touch controls on Android.**

[![release](https://img.shields.io/github/v/release/racha/ForeverGo?label=release&color=b08850)](https://github.com/racha/ForeverGo/releases/latest) [![downloads](https://img.shields.io/github/downloads/racha/ForeverGo/total?label=downloads&color=1689b0)](https://github.com/racha/ForeverGo/releases) [![license](https://img.shields.io/github/license/racha/ForeverGo?label=license&color=555)](LICENSE) [![Discord](https://img.shields.io/discord/1581989614388772996?label=Discord&logo=discord&logoColor=white&color=5865F2)](https://discord.gg/dxD5qAEGK)

<img src=".github/readme/home.jpg" alt="ForeverGo in Silverpine Forest: unit frames, quests, minimap, move stick and spell wheel" width="900">

[Website](https://racha.github.io/ForeverGo) · [Test your device](https://racha.github.io/ForeverGo/testing.html) · [Download](https://github.com/racha/ForeverGo/releases/latest) · [License: GPL-3.0](LICENSE)

</div>

## What it is

ForeverGo installs WoW Forever from Blizzard's servers, signs you in and runs the game on your phone. A bundled addon adds touch controls: a move stick, a spellwheel and an Edit Mode for the HUD. Plug in a controller and the touch UI steps aside.

The game runs as Blizzard's own Windows ARM64 client under Wine with DXVK. Adreno GPUs use a Turnip driver or the phone's own. [Arm Mali and Immortalis](MALI.md), Xclipse and PowerVR support is experimental.

## Install

1. Download `ForeverGo-<version>.apk` from the [latest release](https://github.com/racha/ForeverGo/releases/latest).
2. Check it against the `.sha256` file next to it, if you like.
3. Open the APK on your phone and allow installs from your browser or file manager.

> [!IMPORTANT]
> ForeverGo is signed with a new key. An older build such as WoW Foreverywhere may have a different signature. If Android refuses an update, back up your settings and game data and ask in Discord before removing anything. Device testers can build ForeverGo Dev alongside the play app.

Setup guide: [racha.github.io/ForeverGo](https://racha.github.io/ForeverGo).

## Help test a device

[Phone checklist and report template](CONTRIBUTING.md) · [Website guide](https://racha.github.io/ForeverGo/testing.html) · [Brief for ChatGPT, Codex or Claude Code](https://raw.githubusercontent.com/racha/ForeverGo/main/DEVICE-AGENT.md)

Help us get ForeverGo running on more Android phones and tablets. Tell us where the game stops or which settings got you into the world. Already playing? [Compare two graphics drivers](CONTRIBUTING.md#compare-graphics-drivers) on the same route and share your FPS, heat and any glitches in [Discord](https://discord.gg/dxD5qAEGK). You can do it all on your phone.

## Community

Join the ForeverGo Discord for help, bug reports, testing and chat: [discord.gg](https://discord.gg/dxD5qAEGK)

Share feature suggestions and device compatibility reports there, too. For confirmed bugs, open a [GitHub issue](https://github.com/racha/ForeverGo/issues) with steps to reproduce the problem.

## Requirements

| | |
| :--- | :--- |
| **Chip** | Snapdragon with an Adreno 7xx or 8xx GPU. Other GPUs, such as [Arm Mali](MALI.md), Samsung Xclipse and PowerVR, are experimental and may not run the game |
| **Memory** | 8 GB RAM or more recommended (12 GB+ for smooth multitasking). Devices with 4–6 GB RAM may be closed by Android when loading into the world |
| **Android** | Android 10 or newer, 64-bit |
| **Storage** | About 80 GB free for the game, plus about 4 GB for the app |
| **Account** | A Battle.net account with WoW Forever |

## Phones

**Tested by us:** Samsung Galaxy S26 Ultra (Adreno 840).

**Reported by players**, up to December 17, 2026. We haven't tested these phones ourselves.

| GPU | Phone | Report |
| :--- | :--- | :--- |
| **Snapdragon (Adreno)** | Galaxy Z Fold 8, Z Fold 8 Ultra, OnePlus 15 (Adreno 840) | Runs |
| | Redmagic 12 Pro (Adreno 850) | Runs |
| | Galaxy S24 Ultra (Adreno 750) | Runs |
| | Oppo Find X9 Ultra (Adreno 840), OnePlus 15R (Adreno 829) | Runs |
| | OnePlus 12R (Adreno 740) | Runs, but freezes and crashes |
| | Poco F9 Pro (Adreno 840) | Starts after switching the driver to Turnip Gen8 V41. Not played yet |
| **Mali and Immortalis**, experimental | Motorola Edge 60 Pro (G615) | Runs |
| | Xiaomi 15T Pro (G925) | Runs |
| | Pixel 9 Pro XL (G715) | Runs with lag, on a modified version of the app |
| **Samsung Xclipse**, experimental | Galaxy S26+ with Exynos 2600 | Runs at 25 FPS on very low settings, with the GameNative wrapper and the phone's own driver |
| **PowerVR**, experimental | Pixel 11 Pro, 11 Pro XL | Runs on [Beta 4](https://github.com/racha/ForeverGo/releases) |
| | Pixel 11 Pro Fold | Runs on Beta 4, with the GameNative wrapper and the phone's own driver |

**Not working yet:** Pixel 10 Pro (PowerVR). Players report that the game doesn't load.

If your phone has the same GPU as one that runs, and uses the same driver, ForeverGo likely works on it too. We can't promise it: the Poco F9 Pro needed a different driver from the other Adreno 840 phones.

To report a phone, post in [Discord](https://discord.gg/dxD5qAEGK) with your phone model, chip or GPU, Android version, ForeverGo version, graphics wrapper and driver, and how far you got. Leave out account details, login codes and raw logs.

## Building from source

Follow the [Dev build and test instructions](DEVICE-AGENT.md#build-forevergo-dev) for the SDK, verified runtime downloads, ARM64 session helper, automated tests and safe installation. Then run the Dev build.

```bash
./gradlew --no-daemon --no-watch-fs -Pdev :app:assembleModernDebug
```

Check the exact Dev package before every install. Debug alone can target the play app. [How to contribute a fix](CONTRIBUTING.md#contribute-a-fix).

## Credits

ForeverGo is made by **HouseLegend** ([GitHub](https://github.com/racha) · [CurseForge](https://www.curseforge.com/members/houselegend/projects)).

ForeverGo is a fork of [**WoW Foreverywhere**](https://github.com/YoruDev-Ryland/WoWForeverywhere), which is a fork of [**wow-forever-android**](https://github.com/jaredgei/wow-forever-android) by jaredgei. They build on:

- [**GameNative**](https://github.com/utkarshdalal/GameNative), [**Pluvia**](https://github.com/oxters168/Pluvia), [**Winlator**](https://github.com/brunodev85/winlator) and the [**Bionic Vulkan wrapper**](https://github.com/leegao/bionic-vulkan-wrapper).
- The **WoW Forever RP6 community bundle** and [**arusiasotto**](https://github.com/arusiasotto/wow-forever-a840) for the Proton, DXVK and Turnip builds.
- [**lsfg-vk**](https://github.com/PancakeTAS/lsfg-vk) for frame generation, with the player's own copy of [Lossless Scaling](https://store.steampowered.com/app/993090/Lossless_Scaling/).
- [**Wine**](https://www.winehq.org/), [**Proton**](https://github.com/ValveSoftware/Proton), [**DXVK**](https://github.com/doitsujin/dxvk), [**Mesa**](https://mesa3d.org/), [**FEX-Emu**](https://github.com/FEX-Emu/FEX), [**box64**](https://github.com/ptitSeb/box64) and [**PulseAudio**](https://www.freedesktop.org/wiki/Software/PulseAudio/).

WoW Foreverywhere, GameNative and Winlator are GPL-3.0, and so is ForeverGo. Full details: [`THIRD_PARTY_NOTICES`](THIRD_PARTY_NOTICES).

## Not affiliated with Blizzard

ForeverGo is an unofficial community project. It is not affiliated with or endorsed by Blizzard Entertainment. World of Warcraft, Battle.net and the game art are trademarks or copyrights of Blizzard Entertainment, Inc. The app and this repository contain no game files; the game is downloaded from Blizzard's servers on your device.

## License

[GPL-3.0](LICENSE). Bundled runtime components carry their own licenses; see [`THIRD_PARTY_NOTICES`](THIRD_PARTY_NOTICES).
