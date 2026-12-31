# Server configuration

[Installation](../README.md#install) | [Player guide](player-guide.md) | [What's new](../CHANGELOG.md)

Edit `plugins/BlueMapTradeDirectory/config.yml`. Run `/bmtrades reload`, then refresh BlueMap in your browser.

| I want to… | Where to start |
| --- | --- |
| Let players register a trading hall or limit which merchants appear | [Homes and publication](#homes-and-publication) |
| Give someone access to a command | [Commands and permissions](#commands-and-permissions) |
| Pay Home owners for villager trades | [Villager commissions](#villager-commissions) |
| Add a world or change how often trades update | [Maps and updates](#maps-and-updates) |
| Make chat links clickable or change the page title | [Website settings](#website-settings) |
| Share Home waypoints with players | [JourneyMap](#journeymap) |
| Check a missing shop, villager or icon | [Troubleshooting](#troubleshooting) |

## Commands and permissions

Use `/bmtrades help` to see your commands. Use `/bmtrades status` to check BlueMap and the optional integrations. For clickable links, set [`web.public-url`](#website-settings).

| Command or action | Permission | Default |
| --- | --- | --- |
| `/bmtrades` or `/bmtrades help` | None | Everyone |
| [Search, buy, sell, browse, list homes and open](player-guide.md#search-in-chat) | `tradedirectory.use` | Everyone |
| Personal commission commands | `tradedirectory.use` | Everyone when commissions are enabled |
| `/bmtrades status` | `tradedirectory.status` | Operators |
| `/bmtrades reload` | `tradedirectory.reload` | Operators |
| `/bmtrades reload web` | `tradedirectory.reload` | Operators |
| Register or rename a Home | `tradedirectory.home` | Operators |
| Earn commissions | `tradedirectory.commission` | Operators |
| `/bmtrades commission audit <owner-uuid>` | `tradedirectory.commission.audit` | Operators |

Manage grants and denials in your server’s permissions manager. Status, reload and commission audits are independent. Players with `tradedirectory.use` can collect past earnings even if they no longer have permission to earn commissions.

**Upgrading from 0.9.0.0** Move any grants or denials from `tradedirectory.admin` to `tradedirectory.status` and from `tradedirectory.commission.admin` to `tradedirectory.commission.audit`. The old nodes have no effect.

Players with `tradedirectory.use` can see published trades and coordinates in chat even if the website requires a login. Manage chat access and website access separately.

**[Locate]** requires `tradedirectory.use`. The link appears within 32 blocks of the listed position, including height. Only visible merchants get particles. Otherwise the player gets directions to the listed position. Players can only use links from their own latest results.

## Player shops

Install Shopkeepers to list player shops in the web directory and on BlueMap. Players can filter by shop type. Item Search reads the base currency, higher denomination and exchange rate from Shopkeepers. Villagers always use emeralds. The directory compares prices within each currency. See [Maps and updates](#maps-and-updates) for refresh settings.

## Homes and publication

Players with `tradedirectory.use` can run `/bmtrades list homes` to see their own registered signs. The list counts only merchants published in the directory. It grants no permission to register or edit signs.

Review the publication settings before exposing BlueMap. The Minecraft whitelist does not restrict access to a public website. The public feed includes names, items, prices and exact coordinates.

Write `[Home]` on the first line of a sign and an optional name below it. A Home publishes its creator and coordinates. A Home can expose other players' nearby merchants. Only the creator can edit its registered side. Remove its tag or break the sign to remove the location. It grants no land protection.

- `require-home.player-shops` defaults to false. Player shops can be listed anywhere in an enabled world.
- `require-home.villagers` defaults to true. Villagers must be inside a Home and have traded with a player at least once. The same rules apply to the map and the directory.
- `home-permission-default` defaults to `op` for `tradedirectory.home`. Choose `op`, `everyone` or `none`. Explicit permission grants and denials override that choice.
- `grouping-radius` defaults to 64 horizontal blocks in the same world, including the boundary. It controls Home areas, groups outside Homes and villager commissions. An automatic group never earns commissions.
- The first registered Home reserves its area even while unloaded. Homes in the same world cannot overlap or touch, including Homes owned by the same player. At the default radius, signs must be more than 128 blocks apart horizontally. Height does not count. Rename a sign to keep its registration. Remove the tag or break the sign to release its area.
- A reload that would overlap Homes is rejected. At startup the plugin tries its last working radius if the configured radius conflicts. Without a safe previous radius, it stops and reports the conflicting locations.
- `home-tag` defaults to `[Home]`. Set it before players create signs. Changing it invalidates existing registrations when their chunks load.

## Villager commissions

Commissions are off by default. Set `commissions.enabled: true` and run `/bmtrades reload`. The server funds the reward. Customers pay the villager's normal price. There is no commission data on the map.

An eligible Home owner earns 5% of the emeralds other survival or adventure players spend at villagers inside that Home. The villager's block determines the location. A discounted 15-emerald purchase earns 0.75 emeralds. Four such purchases earn 3 emeralds. Only completed purchases that increase the trade's use count qualify. Selling to villagers, self-trades, Shopkeepers and wandering traders earn nothing.

| Setting under `commissions` | Default | Purpose |
| --- | --- | --- |
| `enabled` | `false` | Enable the listener and commission commands |
| `shadow` | `false` | Simulate earnings in a separate account without payouts |
| `permission-default` | `op` | Default for `tradedirectory.commission`. Accepts `op`, `everyone` or `none` |
| `rate` | `5` | Whole percent from 1 to 100 |
| `daily-limit` | `64` | Emeralds per owner across all Homes |
| `daily-customer-limit` | `16` | Emeralds per customer for each owner across all Homes |

Limits reset at midnight UTC. Set either limit to 0 for unlimited. The final purchase can earn a partial commission up to the limit. Collecting does not reset the limits. Enable both `enabled` and `shadow` to preview the economy. Shadow earnings cannot be converted to real earnings.

Home registration and earning permission are separate. Only operators earn by default. Online owners use their current permissions. Offline owners earn only if their last permission check allowed it and their operator status and the configured default still match. The plugin saves the result when an owner registers a Home, joins or leaves, and for online owners when settings reload. If there’s no saved result, the owner must log in before earning. Permission changes made while the owner is offline take effect on their next login.

Players with `tradedirectory.use` can use the following commands when commissions are enabled.

| Command | Purpose |
| --- | --- |
| `/bmtrades commission status` | Check eligibility at the current location |
| `/bmtrades commission history [page]` | See who bought what at your Homes, the price paid and your commission |
| `/bmtrades commission earnings` | Show lifetime earnings by Home and the remaining balance |
| `/bmtrades commission collect` | Withdraw whole emeralds that fit in inventory. Fractions and unclaimed emeralds remain available |

History shows five rows per page and keeps the latest 100 rows across your Homes. Consecutive purchases by the same player at the same Home share a row if the item, quantity and price match and the purchases fall within 60 seconds of the first trade on the same UTC day. Each trade counts separately toward the limits. The row shows the first purchase time, customer, total quantity, emeralds paid and commission earned. Hover for the Home and a breakdown. Purchases after a daily limit still count toward the quantity and price with zero additional commission.

Click **Older** to continue through the same list. Run `/bmtrades commission history` again to refresh it. Only the owner can view this list in game. Shopkeepers transactions are excluded.

Anyone with `tradedirectory.commission.audit` can use `/bmtrades commission audit <owner-uuid>` to review real and simulated totals. Break the Home sign to remove its registration. The owner keeps past earnings. Manage registration and earning permissions through your server’s permission system.

Back up the private `commissions/` folder together with player data. The plugin saves a pending withdrawal before handing out emeralds and records a matching receipt with the player's inventory. On reconnect, a pending withdrawal with no saved receipt is refunded. The plugin checks the new receipt in Paper's saved player file before confirming collection. Keep player data saving enabled. Avoid restoring either side of a payout independently.

If an account cannot be written, its pending credits go to `commissions/retry/`. Repair the affected account and leave the retry files in place. The server retries every ten seconds and resumes after a restart. If both the account and retry storage are unwritable, restore write access before stopping the server. The temporary memory queue is limited and cannot survive a shutdown.

## Maps and updates

Keep `marker-namespace` stable to preserve BlueMap layer IDs. The separate `storage-namespace` identifies Home signs and JourneyMap waypoints. Both default to `tradedirectory` and require a restart to change. Neither depends on the web directory.

Only loaded worlds with an active BlueMap map are published. List Bukkit world names in `worlds`. Use one distinct BlueMap ID per world. Optional labels change how dimensions appear in the directory. For example:

```yaml
worlds: [survival, survival_nether]
map-ids:
  survival: overworld
  survival_nether: nether
map-labels:
  survival: Mainland
  survival_nether: Nether
```

Set `refresh-seconds` and `browser-refresh-seconds` independently from 5 to 3600. Both default to 15. The server scans loaded villagers without forcing chunks. Shopkeepers supplies its active currency configuration. Retest after Shopkeepers upgrades because the currency adapter uses internal classes.

`layer-order` maps marker set IDs to integer priorities. The default IDs are `tradedirectory-homes`, `tradedirectory-home-areas`, `tradedirectory-shops` and `tradedirectory-villagers`. Other layers keep their own priorities unless configured. A trusted administrator may add a local `map-extra.js` beside `config.yml` to extend the map script. It runs for every map viewer.

Restart to change the directory, sign tag or stored identity. Reload for other settings, then refresh the browser. Keep `homes.json`, `last-seen.json` and `waypoint-visibility/` private and back them up with the world. A clean shutdown clears the trade feed. Other web files remain, and an interrupted shutdown may leave the last feed in place. Stop Paper and move the generated directory outside the web root when retiring the plugin.

## Website settings

Open `tradedirectory/trades.html` under the BlueMap web root. If you also use Sign Markers, give each plugin a different `web.directory`. Keep `public-url` pointed at the BlueMap root, including any reverse proxy prefix. The plugin adds its directory and page name. Without a URL, the command prints a relative path.

```yaml
web:
  public-url: 'https://map.example.org/map/'
  directory: tradedirectory
  site-name: 'Willow Creek'
  page-title: ''
  show-button: true
  button-label: ''
  logo-url: ''
  guide-url: ''
  guide-label: ''
  accent-color: '#6cc349'
  link-color: '#a0e080'
```

Set `web.show-button` to false to hide the map button. The directory remains accessible by command and URL. Use absolute HTTP or HTTPS URLs for the logo and guide. Empty fields keep the built-in heading, button and icon, or omit the guide. Quote six-digit hex colors. For more styling, put `custom.css` beside `config.yml`. The plugin appends it to the generated stylesheet. Only use trusted files. Changes made directly to generated files will be overwritten.

Use a single lowercase directory name with letters, digits, underscores or hyphens. Restart after changing directories. Move the old generated folder outside the web root after verifying the new one. Treat anything on the map as public.

## JourneyMap

Sharing Home waypoints is off by default. When enabled, players with the JourneyMap client mod can find Home names and coordinates in their waypoint manager, even if the website requires a login.

**Already using JourneyMap on the client?** Back up existing maps and waypoints before adding the server plugin. If the server sends a world ID, JourneyMap may open a different folder. See [Keeping existing maps and waypoints](https://github.com/DirtyPeanut/BlueMapSignMarkersExtended/blob/main/docs/configuration.md#keeping-existing-maps-and-waypoints).

Install JourneyMap for Paper. To share Homes and let players decide which ones to show, use these settings in `config.yml`.

```yaml
journey-map:
  enabled: true
  visible-by-default: false
```

Run `/bmtrades reload`. Turn on **G-Homes** in JourneyMap’s waypoint manager. Trade Directory creates the group when it shares the first Home and removes it when empty. Other groups with the same name stay separate.

The group starts hidden for each player unless you set `visible-by-default: true`. New Homes follow the group setting. Players can also hide individual Homes.

On upgrade, existing Home waypoints move out of **Global** with their IDs and individual visibility settings intact. Individually hidden waypoints stay hidden even when the group is on. A group starts hidden if the player hid **Global** or had every previous waypoint in that group turned off. Otherwise, the group starts visible.

Before removing either plugin, set `journey-map.enabled` to `false`, run `/bmtrades reload` and let the directory refresh with JourneyMap still installed.

## Troubleshooting

**A villager is missing.** Check `/bmtrades status` for the number of registered Homes. Trade with the adult villager once. Keep its chunk loaded and wait for the server and browser to refresh. By default, the villager needs to be within 64 horizontal blocks of a registered Home in the same world.

**Player shops is missing.** Check that Shopkeepers is installed and enabled. If only one shop is missing, check `require-home.player-shops` and whether the shop's world has an active BlueMap map.

**The link in chat isn't clickable.** Set `web.public-url` to the address where you open BlueMap. For `https://map.example.org/map/tradedirectory/trades.html`, use `https://map.example.org/map/`. Run `/bmtrades reload`.

**I see item names without icons.** Check `/bmtrades status` and the server log. BlueMap needs a cached Minecraft client for the server's version. Give the first render time to finish.

Compatible add-ons share a generated archive in `item-icon-cache/` under the BlueMap data directory. Each add-on maintains its own pages. Missing artwork falls back to text. Item icons use available vanilla display models and custom potion colors. Enchanted items shimmer, including items with an explicit glint override. An override of false suppresses the effect. Players who prefer reduced motion see a static highlight.
