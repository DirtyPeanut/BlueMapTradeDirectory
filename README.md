<img align="right" width="116" height="116" src="docs/images/logo.png" alt="BlueMap Trade Directory">

# BlueMap Trade Directory

BlueMap Trade Directory adds merchant markers to BlueMap and a separate searchable web directory for villager trades and player shops. Open a marker to see a merchant’s offers, or click coordinates in the directory to locate the merchant on the map.

**[Download](https://github.com/DirtyPeanut/BlueMapTradeDirectory/releases/latest)** · [Installation](#install) · [Player guide](docs/player-guide.md) · [Server settings](docs/configuration.md) · [Changelog](CHANGELOG.md)

![Shop markers and a Home on BlueMap with the XP Froggie trade menu open](docs/images/markers.jpg)

## Features

| Feature | How it works |
| --- | --- |
| Trade directory | Search by item, enchantment or villager profession. See who buys or sells an item and check availability. |
| Item Search | Compare what villagers and player shops charge or pay per item. |
| BlueMap markers | Each merchant pin links to that merchant’s trades. |
| Enchanted books | Compare levels and prices across merchants. |
| In-game search | Find buyers and sellers in chat. Use `/bmtrades buy mending` to compare offers or `/bmtrades browse` to find nearby merchants. Click **Locate** to highlight a nearby merchant or get directions if it’s out of sight. |
| Market grouping | Nearby merchants group automatically. Players can name markets with `[Home]` signs and check their locations with `/bmtrades list homes`. |
| Villager trade commissions | Home owners can earn emeralds, review transactions and collect earnings when commissions are enabled. |
| Server settings | Customize branding, merchant visibility and permissions. |
| Shopkeepers | Include player shops and their configured currencies. |
| JourneyMap | Share Home waypoints in the G-Homes group. |

## Compatibility

| Component | Requirement | Tested versions |
| --- | --- | --- |
| Paper | Required | 26.3 build 278 and 26.4.1 beta build 93 |
| Java | Required | 25 |
| BlueMap | Required | 5.31 |
| Shopkeepers | Optional. Enables player shops | 2.29.0 |
| JourneyMap | Optional. Shares Home waypoints | 6.0.12 |

Players can join with vanilla Minecraft. Only players who want JourneyMap waypoints need the client mod. Villager trades work without Shopkeepers.

## Install

1. Install BlueMap on Paper and verify that the map opens in a browser.
2. Stop Paper. Place the [release JAR](https://github.com/DirtyPeanut/BlueMapTradeDirectory/releases/latest) in `plugins/`. If updating, read the [upgrade notes](CHANGELOG.md#upgrading-from-0900) and replace the old JAR.
3. Start Paper. As an operator, run `/bmtrades status` to check the integrations. Use `/bmtrades help` to see the commands you can run.
4. Trade with a villager. Place a sign nearby with `[Home]` on the first line and `West Market` on the second. Keep the area loaded while the directory updates.
5. Click **Trade directory** on BlueMap. In the web directory, open **Villagers** and expand **West Market**.

## Documentation

### For players

- [Search trades and compare enchanted books](docs/player-guide.md)
- [Compare item prices](docs/player-guide.md#compare-item-prices) or [locate a merchant](docs/player-guide.md#which-librarian-is-it)
- [Find shops that buy your items](docs/player-guide.md#who-buys-what-i-have)
- [Check availability](docs/player-guide.md#is-the-trade-still-available)
- [Register a trading hall](docs/player-guide.md#how-do-i-put-my-trading-hall-on-the-map) or [find your Homes](docs/player-guide.md#where-are-my-homes)
- [Review sales and collect commissions](docs/player-guide.md#how-do-i-collect-commissions)

### For server owners

- [Configuration and permissions](docs/configuration.md#commands-and-permissions)
- [Homes and merchant visibility](docs/configuration.md#homes-and-publication)
- [Villager commissions](docs/configuration.md#villager-commissions)
- [Website branding and clickable chat links](docs/configuration.md#website-settings)
- [JourneyMap setup](docs/configuration.md#journeymap)
- [Troubleshooting](docs/configuration.md#troubleshooting)

## Known limitations

Anyone with directory access or `tradedirectory.use` can see published merchant names, trades and coordinates. By default, player shops can appear anywhere in enabled worlds. Villagers must have traded with a player and be within 64 horizontal blocks of a registered Home. Only operators can register Homes by default.

Stock reflects the last check. A trade may sell out before the next update. Commissions and waypoint sharing are off by default.

## Development

See [Contributing](CONTRIBUTING.md) for the build environment, tests and pull request workflow.

## Support and contributing

[Report a bug or request a feature](https://github.com/DirtyPeanut/BlueMapTradeDirectory/issues/new/choose). Include the plugin version and Paper build with bug reports. Follow the [private reporting instructions](SECURITY.md) for security issues.

## Credits and license

BlueMap Trade Directory shares code for item icons and JourneyMap waypoints with [BlueMap Sign Markers Extended](https://github.com/DirtyPeanut/BlueMapSignMarkersExtended). Either plugin works on its own.

Released under the [MIT license](LICENSE).

## AI disclosure

BlueMap Trade Directory was developed with AI assistance. The plugin icon pairs the BlueMap logo with a pixel art emerald. The map screenshot shows a live shop on BlueMap. The directory screenshots use sample trades.
