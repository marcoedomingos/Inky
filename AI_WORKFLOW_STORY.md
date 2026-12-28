# AI-Powered Workflow Story — *Inky* (Cloud9 × JetBrains: Sky's the Limit Hackathon 2026)

## Category
**Category 3: Event Mini Game** — A 90-second Cloud9 booth arcade platformer built with **Kotlin Multiplatform** (Web, Desktop, Android).

## The Idea
At a Cloud9 booth, fans need a game they can pick up in **5 seconds**, finish in **~90 seconds**, laugh at, and immediately replay to beat the Top-5 leaderboard.

*Inky* starts as a clueless blue droplet waking up in a quiet white void. As you explore and trigger memories, the world gradually transforms into Earth's **Molten Era**, then a mandatory **6-platform volcanic climb** over a sea of lava erupts a geyser that blasts you into **orbit**. After remembering **Newton's Law**, you plunge back down while building a **Snow Mountain** to survive landing in the **Ice Age**, collect Memory Orbs with a **×4 combo loop**, and reach the finale:

> **"You are Earth. Member #3 of Cloud9. Uranus's signal got cut off—he wrote 'Keep going forward, STINKY.'"**

## How JetBrains Tools & AI Accelerated the Build
- **IntelliJ IDEA / JetBrains Air & Junie**: Used as the core development and agent-orchestration workspace for Kotlin Multiplatform (`shared/`, `webApp/`, `androidApp/`, and Desktop `src/`).
- **Iterative visual & playtesting loop**: Instead of coding blind, we paired automated 60 FPS headless walkthrough tests (`GuidedWalkthroughTest.java`) with rendered screenshot audits to catch real visual bugs fast:
  - Stripped baked-in rock banks and feathered bottom seams on `molten_lava_anim.png`.
  - Measured exact pixel-accurate bounding boxes for `molten_platforms.png`, `inky_jump_sprites.png`, `inky_fall_sprites.png`, and `inky_snow_land_sprites.png`.
  - Caught and fixed a checkpoint respawn death loop (moving the Molten Era brazier checkpoint from `x = 9.0` on top of a lava chasm to solid ground at `x = 10.6`).
  - Fixed clipped radial glow boxes, mirrored parallax seams, and overlapping HUD elements.
- **Turning a prototype into a real booth game**: AI-assisted rapid iteration let us layer in double-jump, coyote time, hitstop, screen shake, hurt flash, animated thought-bubble narration, procedural Web Audio SFX, a slow-lighting stone brazier checkpoint, a **frozen-world collapsing soul-guide respawn mechanic**, an illustrated Cloud9 planetary finale, and a persistent **Top-5 Booth Leaderboard** (`localStorage`).

## Architecture Highlights
- **Shared Core (`shared/`)**: Pure Kotlin Multiplatform `GameModel`, `CharacterAnimation`, `MoltenProps`, `MoltenTileset`, `IceProps`, and `IceTileset` shared across Desktop, Web, and Android.
- **Web (`webApp/`)**: Primary booth-ready HTML5 Canvas target with Web Audio procedural SFX, grayscale collapsing soul-mode filter, and persistent Top-5 leaderboard.
- **Automated Verification**: Passing unit, physics, and headless render walkthrough tests (`:test`, `:shared:jvmTest`, `:webApp:compileKotlinJs`, `:androidApp:compileDebugKotlin`).
