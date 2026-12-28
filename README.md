# Inky

No memories. No color. Just a name: Inky.

Inky is a small, self-contained keyboard arcade game. Roll through the white void, leap across the molten era, build a snow pile during a slow-motion fall, and race through the Ice Age to restore every memory. The final reveal brings Earth back to the Cloud9 orbit and explains the name you heard at the beginning.

The project is Kotlin Multiplatform: the deterministic gameplay domain lives in `shared` and is used by the desktop Java game, Android app, and browser game. Android uses Jetpack Compose, desktop uses Swing and Java2D, and the web version uses Kotlin/JS with an HTML canvas. Inky's idle, walk, and jump animations use the transparent 5×5 sprite atlas in `src/main/resources/drawable-nodpi/inky_sprites.png`.

## Requirements

- JDK 17 or newer (required by the Gradle 9.9.4 wrapper).
- Android SDK 37 or newer to build or run the Android app (Android Studio is recommended).
- A desktop environment capable of displaying a Swing window to play the desktop game.
- A current Chrome, Firefox, or Safari browser to play the web version.

## Play

Launch the desktop game from the repository root:

```shell
./gradlew run
```

The first level is the safe, untimed White Void: explore forward with `←`/`→` (or `A`/`D`) and `Space` to jump. As Inky discovers memory triggers in the Void, the volcanic basalt ground, stalactite cavern walls, and glowing magma backdrop gradually materialize around him until he crosses seamlessly into the Molten Era (or press `Enter` to teleport straight into the Molten Era immediately). Leap across bubbling lava chasms, jagged rock spikes, and dripping magma until an endless river of lava blocks the path—step into the erupting geyser jet on the cliff brink to blast nearly into starry orbit! While the camera pans up through the atmosphere into the stars, Earth freezes into the aurora-lit Ice Age below; once Newton's apple and gravity pull Inky back down, tap `Space` repeatedly to grow a 3-stage Snow Mountain to cushion his impact, then bounce off ice spring pads across floating ice ledges, dodge ice crystal spikes, rolling snowballs, icicles, mini blizzard tornados, and spiked frost wheels, and collect every Memory Orb to reach the finish flag. During the Cloud9 reveal, press `Space` to advance the dialogue. On the end card, type three initials, use `Backspace` to edit, and press `Space` to play again.

Open the project in Android Studio and run the `androidApp` configuration, or build its debug APK with:

```shell
./gradlew :androidApp:assembleDebug
```

On Android, tap the canvas or `JUMP` in the White Void to practice; `CONTINUE` begins the timed run. Tap the canvas or `SPACE` control afterward to jump, build the snow pile, advance dialogue, or replay. The simulation pauses when the app is not in the foreground.

### Web

Start the browser development server from the repository root:

```shell
./gradlew :webApp:jsBrowserDevelopmentRun
```

Gradle starts its local development server at `http://localhost:8080/`; open that address in a browser. Alternatively, build static browser files with `./gradlew :webApp:jsBrowserProductionWebpack`; the deployable output is written to `webApp/build/dist/js/productionExecutable/`. Use `Space` or tap the game / `JUMP` button to act, and `Enter` to continue from the practice Void. Type three initials at the results screen; the page pauses the simulation while hidden.

## Build and test

Build the application and run the test suite with:

```shell
./gradlew build
./gradlew test
./gradlew :shared:jvmTest
./gradlew :shared:jsBrowserTest
```

Desktop model tests cover era progression, jumps and hazards, geyser launch, safe and unsafe snow landings, memory retention after retries, reveal progression, initials, and replay resets. Common Kotlin tests exercise the shared game rules and character animation frame selection. A headless Java2D smoke test verifies the sprite changes position during a jump.

## Architecture

- `shared/src/commonMain` owns the platform-independent game model, phase transitions, hazards, collectibles, score, and input actions.
- `inky.GamePanel` handles keyboard events and draws the current state at a fixed 960×540 virtual resolution that scales to the window.
- `inky.InkyGame` is the Swing application entry point.
- `androidApp` separates its presentation ViewModel from the Jetpack Compose screen; the ViewModel delegates every game rule to the shared model.
- `webApp` renders the same shared model and `CharacterAnimation` on a responsive canvas, with browser input and controls outside the game domain.

This keeps gameplay state independent of platform presentation and makes the domain testable without a display or Android runtime. Gradle's `local.properties` is ignored so local SDK paths are not committed.
