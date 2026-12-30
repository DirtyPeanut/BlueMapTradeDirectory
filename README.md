<img align="right" width="116" height="116" src="docs/images/logo.png" alt="BlueMap Trade Directory">

# BlueMap Trade Directory

BlueMap Trade Directory lists villager trades and player shops on a Paper server’s BlueMap website. Each listing shows what the merchant accepts, what the player receives and where the merchant is located.

**[Player guide](docs/player-guide.md)** · [Server settings](docs/configuration.md) · [What's new](CHANGELOG.md)

## Features

- Search by item, enchantment or villager profession on BlueMap or with `/bmtrades` in Minecraft.
- The enchanted books table lists sellers, enchantment levels and prices.
- Each trade shows the items and quantities on both sides. A red minus means sold out. A question mark means stock is unknown. **Last Seen** shows when the directory last checked the merchant.
- Clicking a merchant’s coordinates opens the location on BlueMap. The marker shows the trade count and a **View trades** link.
- A `[Home]` sign groups nearby merchants under a location name.
- Server owners can enable [commissions on villager trades](docs/player-guide.md#how-do-i-collect-commissions). The Home owner receives a share of the emeralds spent by other players. The buyer pays the usual price. Commissions are off by default.

## On BlueMap

Click a shop marker to see how many trades it offers. Choose **View trades** to open that shop in the directory.

![Shop markers and a Home on BlueMap with the XP Froggie trade menu open](docs/images/markers.jpg)

Alex sells 32 rockets for 3 emeralds at West Market. The red minus next to the saddle means it's sold out.

![Trail Supplies at West Market with prices, a sold-out saddle and an enchanted diamond pickaxe](docs/images/shops.png)

Three librarians sell Mending. The one at West Market wants 12 emeralds and a book.

![Enchanted Books comparing the levels, locations and prices of librarian trades at West Market and East Harbor](docs/images/books.png)

## Install

Requires Paper, BlueMap and Java 25. Players can join with vanilla Minecraft.

Tested with Java 25 and BlueMap 5.31 on Paper 26.3 build 278 and Paper 26.4.1 beta build 93. Server-side waypoint sync was tested with JourneyMap 6.0.12 for each Minecraft version. Player shops were tested with Shopkeepers 2.29.0.

1. Install BlueMap for Paper and make sure the map works.
2. Put the plugin JAR in `plugins/` and restart Paper. If you're updating, replace the old JAR first.
3. As an operator, put `[Home]` on the first line of a sign near a villager you've traded with. Put `West Market` on the second line.
4. Open **Trade directory** on BlueMap and select **Villagers**. Expand **West Market** to see the trades.

By default, player shops can appear anywhere in an enabled world. Villagers need a Home within 64 horizontal blocks. Anyone with access to BlueMap can see published names, trades and coordinates. [Review the visibility settings](docs/configuration.md#homes-and-publication) before sharing the map.

Run `/bmtrades` in Minecraft to find the directory or `/bmtrades mending` to search. Set [`web.public-url`](docs/configuration.md#website-settings) to make the link clickable.

## Optional integrations

**Shopkeepers** adds player shops to BlueMap and the directory. Players can filter shops by type. The directory uses the currencies configured in Shopkeepers and shows stock status when available.

**JourneyMap** shares `[Home]` locations as in-game waypoints. Install JourneyMap for Paper and [enable waypoint sharing](docs/configuration.md#journeymap). Players with the JourneyMap client mod can choose which Homes to show under **Global** in the waypoint manager. Sharing is off by default.

## Guides

- [Player guide](docs/player-guide.md) covers searches, stock icons and Home signs.
- [Server settings](docs/configuration.md) covers permissions and map setup.
- [Villager commissions](docs/configuration.md#villager-commissions) explains who earns emeralds and how to test payouts.
- [JourneyMap setup](docs/configuration.md#journeymap) covers shared Home waypoints and existing player maps.

## Build and verify

Use the Gradle wrapper with JDK 25. Run `gradlew.bat clean build` on Windows or `sh gradlew clean build` on Linux and macOS. Install the JAR in `build/libs/` without the `-sources` suffix. See the [changelog](CHANGELOG.md) for the four-part version scheme.

Gradle resolves Paper and BlueMap from their Maven repositories. The Shopkeepers adapter uses the full plugin artifact. For an offline build, put the matching `Shopkeepers-2.29.0.jar` in the ignored `libs/` directory and use a populated Gradle cache. Keep server JARs and generated icon archives out of source control.

Run `node tests/test.cjs` with Playwright and Chrome available for local browser checks. The test intercepts all page requests and uses sample data.

## Credits and license

BlueMap Trade Directory shares code for item icons and JourneyMap waypoints with [BlueMap Sign Markers Extended](https://github.com/DirtyPeanut/BlueMapSignMarkersExtended). Either plugin works on its own.

Released under the [MIT license](LICENSE).

## AI disclosure

BlueMap Trade Directory was developed with AI assistance. The plugin icon pairs the BlueMap logo with a pixel art emerald. The map screenshot shows a live shop on BlueMap. The directory screenshots use sample trades.
