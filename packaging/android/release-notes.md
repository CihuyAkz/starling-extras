**Starling Extras 0.10.0: Starling Extras on Sunrise, Sunrise's new settings, and the fixes from seven Previews.**

## Install

- **Already have Starling Extras:** tap **Update** inside the game.
- **New here, or coming from Horizon Android:** download Starling Extras for your phone below and open it. Almost every phone takes **`starling-extras-0.10.0-arm64-v8a.apk`**. Older 32-bit phones take `armeabi-v7a`, and x86 tablets and emulators take `x86_64` or `x86`.

The first start prepares the game files again, because this Sunrise reads new data from them. It reuses the sounds, languages and other files you already have, but start it on Wi-Fi.

## What's new in 0.10.0

### New

- **Starling Extras is built on Sunrise** (a fork of Horizon), with Starling Extras' phone work on top: the launcher, touch controls, the Bedrock-style inventory, the wardrobe, calibration, custom GPU drivers and diagnostics.
- **Sunrise's new settings screen:** Options > Sunrise Settings… has tabs for General, Display, Quality, Performance, Shaders, Resource Pack Options, Advanced, HDR, Gameplay, Tools and Extras. Shader packs are on the **Shaders** tab, and Sunrise's WGSL packs and Starling Extras' ray tracing run beside them.
- **Turn Off Heavy Packs**, at the top of the Shaders page: the safeguard that turns a shader pack off when the GPU gives up with it on is now a switch.
- **Present Mode drives VSync:** Mailbox or Immediate turn it off, Fifo turns it on. The performance overlay is back in the Advanced settings.
- **Play with Friends:** the Friends icon on the title screen joins a friend's world with an invite code. **Auto-reconnect** after a disconnect, from Sunrise.
- **Create World offers the data packs in the game folder,** and their biomes generate (Terralith).
- **Export a world** as a folder through the phone's file manager.
- **A new app icon,** Starling Extras' own.

### Faster

- **About 5% more FPS:** the frames go to the GPU from a thread of their own. If the game stutters, turn off **Submit Thread** (Sunrise Settings, Advanced).
- **Shader packs with a LOD distance** no longer draw the far land their fog hides, which cost a lot of GPU time.
- **Preparing the game again downloads much less.**

### Mods

- **The catalog reads Sunrise's signed registry,** with Sunrise's official projects and shader packs listed with the others. Mods download from any HTTPS address, each file checked against the checksum its source lists.
- **A native mod installs as the newest version built for your Starling Extras,** and **Compile** builds the mixin mods you have on as one library, so they play together. Compile also adapts native mods made for an older Sunrise or for Starling Extras 0.9.0.
- **A mod that doesn't compile is left out:** the others build and play, and the message at the end names it. **A native mod that stops the game is named,** with **Turn off … and play** and **Start without native mods**.
- **Turning a native mod off takes it out:** its library no longer opens at the next start.
- **The in-game catalog has an Update button,** and **content mods update themselves** when the game starts (the switch is at the bottom of the Mods shelf).
- **Native mods that use Android's audio work,** such as Earshot's voice chat.
- **Horizon mods (`.hmod`) import** from the launcher's Import and from Android's Open with / Share. Horizon's WebAssembly mods, which this game doesn't run, are left out of the catalog.

### Touch controls and GoyControl

- **The touch keys reach the game:** Q (drop), F (swap hands), E (inventory), the hotbar numbers, the chat bar's arrows and Tab, and buttons that press a key. A button's key and mouse buttons also reach the mods' key bindings (Zoom, Supercam, Earshot's push to talk).
- **The sneak and sprint buttons show what the player is doing,** and the Sneak button holds with Sneak: Hold.
- **Holding on a block breaks it** with a shield or food in the offhand, and holding on the screen never raises a shield: it goes up with its own button, or by crouching when Separate Shield Button is off.
- **Free Direction on servers** moves the player where the stick points.
- **GoyControl:** on the touchpad, a finger held still keeps the right button down until it lifts, so sliding drags with it; **two fingers scroll** the screen under the cursor; PRI or SEC held in an inventory drags a stack across the slots; PRI held drags scrollbars and sliders; Scroll Wheel buttons scroll the open screen; buttons bound to 1-9 move the stack under the cursor into that hotbar slot; and a screen opens with the cursor in the middle.
- **Menus no longer jump or lag under a custom button:** an action button presses its key in an inventory only, so the settings' list stays where it is.
- **A custom button at 0% opacity still takes touches,** and touch reaches Replay Studio's bars.

### Launcher

- **The Launcher button is in the H menu;** the pause menu no longer has it. "Open directly in the game" turned off opens the launcher, as it says.
- **Play keeps Cave Culling as you set it,** and **Starling Extras Visuals is in every profile.**
- **Signing in from the launcher** opens Microsoft's page the way the game does, with the code copied to paste there.
- **Open Files opens the game folder,** and moving the game to shared storage takes the launcher's and the catalogs' files along. Six options that did nothing are gone.

### Fixed

- **Going to the background no longer closes the game,** and a start closed while loading keeps Vulkan: only a crash or a freeze moves the game to OpenGL ES.
- **Shader packs on OpenGL ES:** a pack that can't draw the terrain there stays off and says it needs Vulkan, instead of black leaves and held items. Leaves no longer show the trunk through their edges, and turning a pack on no longer fails with "block entity types changed".
- **Frame generation is off on Android,** where it crashed.
- **Skin Customization:** Import Cape and Import Skin work in the game.
- **Resource packs and shaders you already had** stay installed, and zipped packs show in the list on 32-bit phones.
- **Importing a zip of the game's files** (from Starling Extras 0.8.0) works, and importing a file no longer fails with "Cross-device link".
- **A launcher that closes in the graphics driver** uses OpenGL ES the next time, and the graphics API chosen in Diagnostics sets the launcher's too. The Diagnostics recovery screen changes the profile that crashed.
- **The mods catalog's pages** no longer repeat or skip mods, and an install that waits for another says so.
- **A mouse's back button** uses the item, **Sunrise Settings' page list** scrolls with a finger, the **language page** no longer opens the keyboard over the list, a **flat world** stays flat, and **passwords with `§`** sign in to Ely.by.

## Report a bug

Open an [issue](https://github.com/starling-client/starling/issues/new/choose) with the diagnostic ZIP: **Options > Diagnostics > Export**, or long-press the app icon > **Diagnostics** if the game can't open. On Discord, `/crash` walks you through it.

## Not sure which APK to install?

Take a screenshot of this page on your phone and send it to an AI assistant, like ChatGPT, asking it to look up your phone's model: it will tell you which APK fits your phone.
