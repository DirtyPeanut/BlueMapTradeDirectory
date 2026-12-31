# What's new in BlueMap Trade Directory

Versions use four numbers for milestone, major feature, minor feature and bug fix, in that order.

## 0.9.1.0

### What's new

- **Compare item prices in the web directory.** Enter an item or enchantment in **Item Search**. Expand an item to see what you can buy and sell across villagers and player shops. Use the dropdown to filter by direction. Compare unit prices within each currency. Mixed payments and barter follow the priced offers.
- **Check your Homes.** Run `/bmtrades list homes` to see your signs, grouping radius, listed villagers and shops, and commission eligibility.
- **Search trades in chat.** Use `/bmtrades search mending` to see matching offers from villagers and player shops. Each row shows what you pay and what you get.
- **Find buyers and sellers.** Use `/bmtrades buy efficiency 5` to find Efficiency 5 offers or `/bmtrades sell carrot` to find buyers for your carrots. Leave out the item name to search for what you're holding in your main hand.
- **Compare offers.** Available trades appear first. Comparable offers sort by price per item, then distance. Chat shows five results per page and flags sold-out trades, closed shops and unknown stock.
- **Identify a merchant in game.** Click **[Locate]** within 32 blocks to see particles above a merchant for five seconds. If you can’t see the merchant, you get directions to its listed position. Only you see the result.
- **Find nearby merchants.** Run `/bmtrades browse` to see merchants in your world, nearest first. Hover over a result for the market name, coordinates and the last check time. If the server has `web.public-url` set, click the result to locate the merchant on BlueMap.
- **Home waypoints have their own JourneyMap group.** Turn **G-Homes** on or off to show or hide all Homes. You can still hide individual waypoints.

### Other improvements

- The directory hides tabs with no trades. When no trades are listed, the tabs and filters disappear until the next trades arrive.
- `/bmtrades` and `/bmtrades help` show the commands you can use. Tab completion suggests items, enchantments and professions from published trades.
- Chat searches use the same visibility settings as the web directory. Searching doesn't load chunks or scan the world.

### Bug fixes

- **Enchanted Books** now sorts matching payments by price per book. A trade for a plain book alone used to sort as free. Barter now appears last within each level.
- Searching for `Efficiency 5` now excludes books with Efficiency 4 and a different level 5 enchantment. The same search works across directory tabs and chat.

### Upgrading from 0.9.0.0

Replace the JAR and restart Paper. Existing Homes, commission balances and transaction history carry over.

Everyone with `tradedirectory.use` can now see published trades and coordinates in chat. Review this permission if your web map requires a login.

Synced Home waypoints move into **G-Homes** automatically. Keep `waypoint-visibility/` so players retain their individual settings. Groups with no previously visible waypoints stay hidden on upgrade. The group starts hidden by default for new players. New Homes follow the group setting.

If you use a permissions manager, move both grants and denials to the new nodes. Both still default to operators. The old nodes have been removed.

- `tradedirectory.admin` becomes `tradedirectory.status` for `/bmtrades status`.
- `tradedirectory.commission.admin` becomes `tradedirectory.commission.audit` for `/bmtrades commission audit <owner-uuid>`.

Offline Home owners need a saved permission check to earn commissions. Owners without one start earning after they log in if they have `tradedirectory.commission`.

Update any scripts or command menus that use the old commands.

- Replace `/bmtrades mending` with `/bmtrades search mending` for chat results or `/bmtrades open mending` for the web link. Use `/bmtrades open` to open the full directory.
- Use `/bmtrades commission status` to check eligibility at your location. Use `/bmtrades commission earnings` for both your balance and lifetime earnings by Home. This replaces `/bmtrades balance` and `/bmtrades earnings`.
- Use `/bmtrades commission history` and `/bmtrades commission collect` in place of `/bmtrades history` and `/bmtrades collect`.
- `/bmtrades commission revoke` has been removed. Break the Home sign to remove its registration. The owner keeps past earnings.
- Replace `/bmtrades web` with `/bmtrades reload web`. Use `/bmtrades reload` as before for configuration changes.

[Player guide](https://github.com/DirtyPeanut/BlueMapTradeDirectory/blob/main/docs/player-guide.md) · [Server settings](https://github.com/DirtyPeanut/BlueMapTradeDirectory/blob/main/docs/configuration.md)

## 0.9.0.0

BlueMap Trade Directory adds merchant markers to BlueMap and a separate web directory for villager trades and player shops.

### Finding trades

- Search the web directory by item, enchantment or villager profession. In Minecraft, `/bmtrades mending` gives you the address of the Mending search results. Set `web.public-url` to the BlueMap root to make links clickable. Switching between shops and villagers keeps your search.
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

Use `/bmtrades balance` to check earnings and `/bmtrades collect` to withdraw emeralds. Server owners can [configure commissions](docs/configuration.md#villager-commissions) and test the rate and daily limits in shadow mode before enabling payouts.

### Installation and integrations

BlueMap Trade Directory requires Paper and BlueMap. This release was tested on Paper 26.3 build 278 and Paper 26.4.1 beta build 93 with Java 25 and BlueMap 5.31. Install the JAR in `plugins/` and restart Paper.

- Shopkeepers adds player shops and supplies the configured currencies.
- JourneyMap can display Home waypoints. Sharing is off by default.
- BlueMap Trade Directory handles Home signs independently of BlueMap Sign Markers Extended.

Run `/bmtrades status` to check integrations and `/bmtrades reload` to apply configuration changes.

See [server settings](docs/configuration.md) for permissions and map visibility.
