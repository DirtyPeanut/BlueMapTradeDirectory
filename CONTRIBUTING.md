# Contributing to BlueMap Trade Directory

For a bug, describe what you expected and what happened. Include the versions of Paper, BlueMap and any optional plugins involved. For a feature request, explain what a player or server owner needs to do. Follow [Security](SECURITY.md) for private reports.

## Build and verify

Use the Gradle wrapper with JDK 25. Run `gradlew.bat clean build` on Windows or `sh gradlew clean build` on Linux and macOS. Install the JAR in `build/libs/` without the `-sources` suffix. See the [changelog](CHANGELOG.md) for the four-part version scheme.

Gradle resolves Paper and BlueMap from their Maven repositories. The Shopkeepers adapter uses the full plugin artifact. For an offline build, put the matching `Shopkeepers-2.29.0.jar` in the ignored `libs/` directory and use a populated Gradle cache. Keep server JARs and generated icon archives out of source control.

Run `node tests/test.cjs` with Playwright and Chrome available for local browser checks. The test intercepts all page requests and uses sample data.

On a local Paper server, run `/bmtrades browse` with two players near the same merchant. Check that only the player who clicks **[Locate]** sees particles. Test `/bmtrades list homes` as the sign owner and as another player. With JourneyMap enabled, check **G-Homes** after a reload and restart.

## Pull requests

1. Create a branch from `main`. Keep each change focused and add a regression test for changed behavior.
2. Run the build and relevant checks above. Describe what you tested, including any checks that still need a live server.
3. Explain how the change affects existing trades, Homes and commission balances. Document any migration steps.
4. Update the [player guide](docs/player-guide.md) or [server settings](docs/configuration.md) if behavior changes. The [marketplace listing](docs/listing.md) is a summary. Keep detailed instructions in the guides.

Keep logs, credentials, player data and server files out of commits. Contributions use the [MIT license](LICENSE).
