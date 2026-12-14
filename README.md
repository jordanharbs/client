# JordyClient (Minecraft 26.3 Fabric)

A custom DonutSMP & Streamer utility client built for **Minecraft Java Edition 26.3 (Fabric)**.

## Features
- **Profile Header**: Displays the active player's Minecraft skin, username, and live DonutSMP balance (auto-parsed from the right-side scoreboard or `/bal` chat output). Works dynamically for any player using the mod.
- **Messages**: Quick-DM online DonutSMP players (`/msg <username> <message>`) with online player autocomplete/quick-select from the tab list.
- **Balance Tracker**: Tracks current balance, refreshes via `/bal`, and calculates your net daily gain/loss (persisted per day in `config/jordyclient.json`).
- **RTP & RTPQ**: One-click region teleportation (`/rtp east`, `/rtp west`, `/rtp oce`, `/rtp eucentral`, `/rtp euwest`, `/rtp asia`) plus instant `/rtpq`.
- **Custom HUD Text**: Add multiple custom on-screen HUD text overlays with customizable color, scale/size, and drag-and-drop positioning.
- **Stream Auctions & Payment Overlay**: Select any item in the game (or held item), configure minimum bid, estimated worth, and custom countdown timer, track live chat bids & `(username) paid you ...` events, and trigger animated on-screen payment alert banners + sound effects.
- **Texture Packs Manager**: Scans your `.minecraft/resourcepacks` folder and lets you toggle packs on/off directly inside JordyClient.
- **Lootdrop Finder (DonutSMP Region & Seed Map)**: Import any world seed, view the full 9x9 DonutSMP region border grid (`-225k` to `+225k` across Oceania, NA West, NA East, Asia, EU West, EU Central), filter/search by biome/structure description (e.g., *"Savanna village next to an ocean"*), and pinpoint matching coordinates and Region ID (1–81).

## Building with GitHub Actions
1. Create a new GitHub repository and upload all files from this ZIP.
2. Go to the **Actions** tab in your GitHub repository — the `Build JordyClient (Fabric 26.3)` workflow will automatically compile the mod using JDK 25 and Gradle.
3. Download the compiled `jordyclient-1.0.0+26.3.jar` from the workflow **Artifacts** section and place it in `.minecraft/mods` alongside **Fabric API 26.3**.

## Default Keybind
- Press **Right Shift** (`RSHIFT`) in-game to open the **JordyClient** menu (rebindable under *Options -> Controls -> Key Binds -> JordyClient*).
