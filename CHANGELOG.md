# What's new in BlueMap TradeDirectory

Versions use four numbers for milestone, major feature, minor feature and bug fix, in that order.

## 0.9.0.0 beta

BlueMap TradeDirectory adds a searchable directory of villager trades and player shops to BlueMap. Players can compare prices and click the coordinates of a trade to see its location on the map.

### Finding trades

- Search by item or enchantment in BlueMap or use `/bmtrades` in Minecraft. Try `/bmtrades mending` and follow the link in chat. Set `web.public-url` to the BlueMap root to make links clickable. Switching between shops and villagers keeps your search.
- Filter player shops by trade type to see who buys or sells an item.
- Compare enchanted books by enchantment, level and price. The comparison excludes closed shops and sold-out trades.
- Item icons on both sides of a trade show potion colors and enchantment glint, including glint overrides on custom items.

**Last Seen** shows when the directory last checked a shop or villager. A red minus indicates a sold-out trade. A question mark means stock is unknown. Available trades have no status icon.

### Map visibility

By default, player shops can appear anywhere in an enabled world. Villagers appear only after a player has traded with them and they are within 64 horizontal blocks of a `[Home]` sign in the same world. Server owners can set the Home requirement separately for shops and villagers.

Place `[Home]` on the first line of a sign to group nearby merchants. The second line can include a location name. Only operators can register Homes by default. Grant `tradedirectory.home` to allow other players to register them.

Anyone with access to BlueMap can see published names, trades and coordinates. A Home can include merchants belonging to other players.

Homes cannot overlap. The first registered sign reserves the area. At the default radius, Home signs in the same world must be more than 128 blocks apart. The same `grouping-radius` applies to merchants outside Homes.

### Optional villager commissions

Home owners can earn a percentage of the emeralds other players spend at nearby villagers. The server pays the commission. The buyer pays the usual price. Commissions are off by default.

Home owners can use `/bmtrades history` to see who traded, how much they spent and what each sale earned. Repeated purchases share a row. The command shows five rows at a time and keeps the latest 100.

Use `/bmtrades balance` to check earnings and `/bmtrades collect` to withdraw emeralds. Server owners can [configure commissions](README.md#villager-commissions) and test the rate and daily limits in shadow mode before enabling payouts.

### Installation and integrations

BlueMap TradeDirectory requires Paper and BlueMap. This beta was tested on Paper 26.3 build 278 and Paper 26.4.1 beta build 93 with Java 25 and BlueMap 5.31. Install the JAR in `plugins/` and restart Paper.

- Shopkeepers adds player shops and supplies the configured currencies.
- JourneyMap can display Home waypoints. Sharing is off by default.
- BlueMap TradeDirectory handles Home signs independently of BlueMap Sign Markers Extended.

Run `/bmtrades status` to check integrations and `/bmtrades reload` to apply configuration changes. For a [web-only update](README.md#publish-a-web-only-update), stage the JAR and run `/bmtrades web` without restarting Paper.

See the [setup guide](README.md#install) for permissions and publication settings.
