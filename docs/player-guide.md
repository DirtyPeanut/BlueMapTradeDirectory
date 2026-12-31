# Where can I buy a Mending book?

[Installation](../README.md#install) | [Server settings](configuration.md) | [What's new](../CHANGELOG.md)

On BlueMap, click **Trade directory**. Open **Item Search**, choose **I want to buy** and type `mending`.

In Minecraft, run `/bmtrades buy mending`. Each row shows what you pay on the left and what you get on the right. Hover over a row for the merchant, market name, coordinates and last seen time. If the server has a public BlueMap URL, click the row to open the map at that merchant.

### Search in chat

| Command | What you'll see |
| --- | --- |
| `/bmtrades search librarian` | Trades matching an item, enchantment, merchant, profession or Home |
| `/bmtrades buy efficiency 5` | Merchants selling items with Efficiency 5 |
| `/bmtrades sell carrot` | Merchants buying carrots |
| `/bmtrades buy` or `/bmtrades sell` | Offers for the item in your main hand |
| `/bmtrades browse` | Merchants in your world, nearest first. Hover for the market name |
| `/bmtrades list homes` | Your registered Homes, locations, radius, merchant counts and commission eligibility |
| `/bmtrades open [term]` | The web directory address with an optional search |
| `/bmtrades` or `/bmtrades help` | Commands you can use |

Available offers come first. Comparable offers sort by price per item, then distance. Distance includes height. Merchants in other worlds show the world name. Chat uses the same published trades as the directory. Stock can change between updates.

Click **Next** or **Previous** to see five results at a time. You can also type `/bmtrades buy mending --page 2`. Keep holding the same item when paging through a main-hand search.

### Compare item prices

Open **Item Search** to search villagers and player shops together. Enter an item or enchantment. **All items** searches both sides of each trade. Expand an item to see **You buy** and **You sell** offers separately. Choose **I want to buy** or **I want to sell** to narrow the results. Each row shows what you pay on the left and what you get on the right. Click the merchant for all their trades or the coordinates to open BlueMap.

![Glass offers grouped under You buy and You sell, with unit prices in emeralds and gold ingots](images/items.png)

Ivy charges 0.25 gold ingots per glass block. Tess charges 0.5. The librarian charges emeralds, so that offer is listed separately. Available offers come first within each currency. When you sell, the highest payout per item comes first.

Each item variant has one heading. Different enchantments appear separately. Villagers use emeralds. Player shops use the currencies configured in Shopkeepers. Item Search converts higher denominations to the base currency and compares offers within each currency. Mixed payments follow the priced offers, then barter. Both show the full trade with the unit price left blank.

### Compare books in the directory

Click **Enchanted Books** to compare prices. Look at the level first. Efficiency 4 and Efficiency 5 appear together, with the higher level first. At each level, currency-only offers come first, followed by offers requiring extra items, then barter. Prices sort per book within each group of matching requirements.

![Three Mending offers from 12 to 23 emeralds, each requiring a book](images/books.png)

The cheapest Mending book here is at West Market. Bring 12 emeralds **and a book**. Click the coordinates next to West Market to open BlueMap at that librarian.

## Which librarian is it?

Click **[Locate]** at the start of a chat result within 32 blocks. If the merchant is in sight, green particles appear above it for five seconds. Only you see them. Otherwise, chat shows the last listed coordinates and how many blocks to move in each direction. Clicking the trade itself still opens BlueMap if your server has a public map URL.

**[Locate]** also works for player shops, including sign shops. Links expire after a minute or when you get another page of results. Run `/bmtrades browse` to refresh them.

In the web directory, switch to **Villagers**. Your search stays in the box. Click a location to expand it. The coordinates beside each librarian take you to that villager. The coordinates beside the location name take you to the group.

![A search for Mending with East Harbor expanded to show two librarians at different coordinates](images/villagers.png)

Already looking at a villager pin on BlueMap? Click **View trades** to open that merchant’s offers in the web directory. Click **Show all merchants** to go back to the list.

## Who buys what I have?

Let's say you have a chest full of carrots. Open **Player shops**, search for `carrot` and select **Buying**. The filter describes what the shop does. Check **You Pay** for the item you're bringing.

Need rockets instead? Choose **Selling** and search for `rocket`. Clear the search to see what else the shop sells.

![Alex sells 32 rockets for 3 emeralds and a diamond pickaxe for 3 emeralds and 2 emerald blocks](images/shops.png)

The pickaxe costs 3 emeralds and 2 emerald blocks. Point at a currency icon to see its name. Your server may use different items for money.

## Why is a tab missing?

**Player shops** and **Villagers** appear when they have listed trades. **Enchanted Books** needs at least one book for sale from an open merchant. Sold-out books are excluded. Books with unknown stock still appear.

If there are no trades, the directory shows **No trades listed yet** and hides the tabs and filters. They return automatically when trades appear. A search with no matches keeps the tabs visible.

## Is the trade still available?

**Last Seen** tells you when the directory last checked the merchant. Someone else may have bought the last item since then.

- A red minus means the trade sold out.
- A padlock means the shop is closed.
- A question mark means the directory couldn't confirm stock.
- An available trade has no status icon.

Hover over or tap a status icon for details. **Enchanted Books** leaves out closed shops and sold-out trades.

## How do I put my trading hall on the map?

Let's say you want to call it West Market. Put this on a sign near the villagers.

```text
[Home]
West Market
```

By default, only operators can register a Home. If you need permission, ask your server owner for `tradedirectory.home`.

Trade with a villager at least once. Keep the chunk loaded while the directory updates. Open **Villagers** and look for **West Market**. If you registered the sign as Alex, the heading reads **West Market (Alex)**.

Anyone who can see the map can see your name and the location. The Home can include other players' merchants. It doesn't protect the land.

## Where are my Homes?

Run `/bmtrades list homes`. The counts include only listed villagers and player shops. If your server has a public map URL, click a Home to find the sign on BlueMap. Edit the sign to rename the Home or break it to remove the registration.

## Why can't I put a Home here?

The first sign reserves the area, even when nobody is nearby. Two Homes can't overlap or touch. At the default radius of 64 blocks, the signs need to be more than 128 blocks apart. Putting one upstairs won't help. This also applies if both signs are yours.

To rename your Home, edit the name below `[Home]`. To release the area, remove the tag or break the sign.

If your server shares Homes with JourneyMap, turn on **G-Homes** in the waypoint manager and look for **West Market**. The group starts hidden by default. You can turn off individual Homes and leave the rest visible.

## How do I collect commissions?

If your server has [villager commissions](configuration.md#villager-commissions) enabled, stand near the villager and run `/bmtrades commission status` to check the area. Permission to put up a Home sign is separate from permission to earn commissions.

At 5%, a player spending 12 emeralds on that Mending book earns you 0.60 emeralds. After two sales, you can collect one emerald and keep 0.20 on your balance. The customer pays the usual price. Your own trades and player shop sales don't count.

| I want to… | Command |
| --- | --- |
| See who traded and what they bought | `/bmtrades commission history` |
| Check my balance and lifetime earnings by Home | `/bmtrades commission earnings` |
| Collect whole emeralds that fit in my inventory | `/bmtrades commission collect` |

History shows five rows at a time. Repeated purchases can share a row. Hover over it for details. Click **Older** for the next page or run `/bmtrades commission history` again to see new purchases.
