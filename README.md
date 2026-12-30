# BlueMap TradeDirectory

BlueMap TradeDirectory adds a searchable directory of player shops, villagers and enchanted books to BlueMap. Players can follow a map pin to the trades, search by item or enchantment, and jump back to the map.

## Where can I buy a Mending book?

Type `/bmtrades mending` in Minecraft. Follow the link in chat, or open the trade directory in BlueMap and search for `mending`. Switch between **Player shops** and **Villagers** without typing it again. Click the coordinates to see where to go.

Want to compare prices? Open **Enchanted Books**. Closed shops and sold-out offers drop out of the comparison. In the shop and villager lists, **Last Seen** tells you when the directory last checked that merchant. A question mark means the directory couldn't confirm stock. Available trades have no status icon.

## How do I group my villagers?

If you have permission to register a Home, put a sign near your trading hall. For example, to call it West Market, write this on the sign.

```text
[Home]
West Market
```

By default, villagers appear once someone has traded with them and they're within 64 blocks of a Home. Height doesn't count. The sign also puts your name and coordinates on the map. Check [who can register a Home](#homes-and-publication) before you place one.

## Install

Requires Paper, BlueMap and Java 25. Put the plugin JAR in `plugins/` and restart Paper. Shopkeepers adds player shops. JourneyMap can send Home waypoints to players who use its client mod. Both integrations are optional.

Tested with Java 25 and BlueMap 5.31 on Paper 26.3 build 278 and Paper 26.4.1 beta build 93. Server-side waypoint sync was tested with JourneyMap 6.0.12 for each Minecraft version. Player shops were tested with Shopkeepers 2.29.0.

Review the publication settings before exposing BlueMap. The Minecraft whitelist does not restrict access to a public website. The public feed includes names, items, prices and exact coordinates. A Home can include another player's merchants.

Open `tradedirectory/trades.html` under the BlueMap web root. The plugin publishes its own web assets. BlueMap's matching cached Minecraft client supplies the artwork. Compatible add-ons share a generated archive in `item-icon-cache/` under the BlueMap data directory. Each add-on maintains its own pages. Missing artwork falls back to text. Item icons use available vanilla display models and custom potion colors. Enchanted items shimmer, including items with an explicit glint override. An override of false suppresses the effect. Players who prefer reduced motion see a static highlight.

## Commands and permissions

Edit `plugins/BlueMapTradeDirectory/config.yml`. Run `/bmtrades reload` and refresh the browser. Use `/bmtrades status` to check the connection and item icons. Restart Paper if the Java code or `web.directory` changes. JourneyMap sharing is opt-in. Set `web.show-button: false` to hide the map button while keeping the page and command.

| Command | Permission | Default |
| --- | --- | --- |
| `/bmtrades` | `tradedirectory.use` | Everyone |
| `/bmtrades mending` | `tradedirectory.use` | Everyone |
| `/bmtrades status` | `tradedirectory.admin` | Operators |
| `/bmtrades reload` | `tradedirectory.reload` | Operators |
| `/bmtrades web` | `tradedirectory.reload` | Operators |

### Publish a web-only update

Use this for changes to the website alone. For a version upgrade, replace the JAR and restart Paper.

1. Build the JAR with only the existing templates in `src/main/resources/web/` changed. Keep the same Java code, version and build tools.
2. Upload the finished JAR to Paper's update folder (normally `plugins/update/`) under the exact filename of the installed JAR. Keep the running file in place.
3. Run `/bmtrades web`. Refresh `trades.html` and hard-refresh any open BlueMap tabs to see map script and style changes.
4. Leave the staged file in place. The running plugin keeps the templates across configuration reloads. Paper installs the JAR at the next normal restart.

The command compares both archives and reads only supported web templates. It keeps the configured branding and generated data. A failed check leaves the page unchanged. Paper can still install a rejected JAR on restart, so move any unwanted update out of the update folder. To roll back before restart, stage a copy of the original JAR and run the same command again.

For clickable links set `web.public-url`. Commands control access to in-game actions only. Use the web server's access controls to restrict who can read published files.

## Homes and publication

Write `[Home]` on the first line of a sign and an optional name below it. A Home publishes its creator and coordinates. A Home can expose other players' nearby merchants. Only the creator can edit its registered side. Remove its tag or break the sign to remove the location. It grants no land protection.

- `require-home.player-shops` defaults to false. Player shops can be listed anywhere in an enabled world.
- `require-home.villagers` defaults to true. Only established villagers inside a Home appear. The server filters JSON and markers before publication.
- `home-permission-default` defaults to `op` for `tradedirectory.home`. Choose `op`, `everyone` or `none`. Explicit permission grants and denials override that choice.
- `grouping-radius` defaults to 64 horizontal blocks in the same world, including the boundary. It controls Home areas, groups outside Homes and villager commissions. An automatic group never earns commissions.
- The first registered Home reserves its area even while unloaded. Homes in the same world cannot overlap or touch, including Homes owned by the same player. At the default radius, signs must be more than 128 blocks apart horizontally. Height does not count. Rename a sign to keep its registration. Remove the tag or break the sign to release its area.
- A reload that would overlap Homes is rejected. At startup the plugin tries its last working radius if the configured radius conflicts. Without a safe previous radius, it stops and reports the conflicting locations.
- `home-tag` defaults to `[Home]`. Set it before players create signs. Changing it invalidates existing registrations when their chunks load.
- JourneyMap sharing starts disabled. Set `journey-map.enabled` to true to share public Home pins. Set it to false and wait a refresh before removing the plugin to withdraw those waypoints. `journey-map.visible-by-default` defaults to false.

**Already using JourneyMap on the client?** Adding the server plugin can change which folder JourneyMap opens. Back up personal maps and waypoints before connecting. See [Keeping existing maps and waypoints](https://github.com/DirtyPeanut/BlueMapSignMarkersExtended/blob/main/docs/configuration.md#keeping-existing-maps-and-waypoints) before enabling world IDs.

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

Home registration and earning permission are separate. Only operators earn by default. Online owners use their current permissions. For an offline owner the plugin uses their last observed permission at registration, login or logout. A changed operator status or default requires a new permission check. Without a saved decision, the configured default applies. Changes made by an external permissions plugin while a player is offline may require a login.

Players with `tradedirectory.use` can use the following commands when commissions are enabled.

| Command | Purpose |
| --- | --- |
| `/bmtrades commission` | Check eligibility at the current location |
| `/bmtrades balance` | Show the current balance |
| `/bmtrades history [page]` | See who bought what at your Homes, the price paid and your commission |
| `/bmtrades earnings` | Show lifetime earnings by Home and the remaining balance |
| `/bmtrades collect` | Withdraw whole emeralds that fit in inventory. Fractions and unclaimed emeralds remain available |

History shows five rows per page and keeps the latest 100 rows across your Homes. Consecutive purchases by the same player at the same Home share a row if the item, quantity and price match and the purchases fall within 60 seconds of the first trade on the same UTC day. Each trade counts separately toward the limits. The row shows the first purchase time, customer, total quantity, emeralds paid and commission earned. Hover for the Home and a breakdown. Purchases after a daily limit still count toward the quantity and price with zero additional commission.

Click **Older** to continue through the same list. Run `/bmtrades history` again to refresh it. Only the owner can view this list in game. Shopkeepers transactions are excluded.

Operators with `tradedirectory.commission.admin` can use `/bmtrades commission audit <owner-uuid>` to review real and simulated totals. Look at a sign and use `/bmtrades commission revoke` to remove its Home registration. The sign text stays in place and past earnings remain with the owner. Remove registration permission separately to prevent re-registration.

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

Use the same `web` keys in each plugin's `config.yml`. Set a different `directory` for each plugin. Keep `public-url` pointed at the BlueMap root, including any reverse proxy prefix. The plugin adds its directory and page name. Without a URL, the command prints a relative path.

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

## Build and verify

Use the Gradle wrapper with JDK 25. Run `gradlew.bat clean build` on Windows or `sh gradlew clean build` on Linux and macOS. Install the JAR in `build/libs/` without the `-sources` suffix. See the [changelog](CHANGELOG.md) for the four-part version scheme.

Gradle resolves Paper and BlueMap from their Maven repositories. The Shopkeepers adapter uses the full plugin artifact. For an offline build, put the matching `Shopkeepers-2.29.0.jar` in the ignored `libs/` directory and use a populated Gradle cache. No server JARs or generated graphics belong in source control.

Run `node tests/test.cjs` with Playwright and Chrome available for local browser checks. The test intercepts all page requests and uses sample data.

## Credits and license

BlueMap TradeDirectory shares code for item icons and JourneyMap waypoints with [BlueMap Sign Markers Extended](https://github.com/DirtyPeanut/BlueMapSignMarkersExtended). Either plugin works on its own.

Released under the [MIT license](LICENSE).
