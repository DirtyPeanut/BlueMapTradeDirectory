# Where can I buy a Mending book?

[Installation](../README.md#install) | [Server settings](configuration.md) | [What's new](../CHANGELOG.md)

On BlueMap, click **Trade directory**. In the web directory, type `mending` in the search box.

In Minecraft, `/bmtrades mending` gives you the address of the same search results. If your server has enabled clickable links, follow the link in chat.

Click **Enchanted Books** to compare prices. Look at the level first. Efficiency 4 and Efficiency 5 appear together, with the higher level first.

![Three Mending offers from 12 to 23 emeralds, each requiring a book](images/books.png)

The cheapest Mending book here is at West Market. Bring 12 emeralds **and a book**. Click the coordinates next to West Market to open BlueMap at that librarian.

## Which librarian is it?

Switch to **Villagers**. Your search stays in the box. Click a location to expand it. The coordinates beside each librarian take you to that villager. The coordinates beside the location name take you to the group.

![A search for Mending with East Harbor expanded to show two librarians at different coordinates](images/villagers.png)

Already looking at a villager pin on BlueMap? Click **View trades** to open that merchant’s offers in the web directory. Click **Show all merchants** to go back to the list.

## Who buys what I have?

Let's say you have a chest full of carrots. Open **Player shops**, search for `carrot` and select **Buying**. The filter describes what the shop does. Check **You Pay** for the item you're bringing.

Need rockets instead? Choose **Selling** and search for `rocket`. Clear the search to see what else the shop sells.

![Alex sells 32 rockets for 3 emeralds and a diamond pickaxe for 3 emeralds and 2 emerald blocks](images/shops.png)

The pickaxe costs 3 emeralds and 2 emerald blocks. Point at a currency icon to see its name. Your server may use different items for money.

If you don't see **Player shops**, ask your server owner whether Shopkeepers is enabled.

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

## Why can't I put a Home here?

The first sign reserves the area, even when nobody is nearby. Two Homes can't overlap or touch. At the default radius of 64 blocks, the signs need to be more than 128 blocks apart. Putting one upstairs won't help. This also applies if both signs are yours.

To rename your Home, edit the name below `[Home]`. To release the area, remove the tag or break the sign.

If your server shares Homes with JourneyMap, open **Global** in the waypoint manager and turn on **West Market**. New Home waypoints start hidden by default.

## How do I collect commissions?

If your server has [villager commissions](configuration.md#villager-commissions) enabled, stand near the villager and run `/bmtrades commission` to check the area. Permission to put up a Home sign is separate from permission to earn commissions.

At 5%, a player spending 12 emeralds on that Mending book earns you 0.60 emeralds. After two sales, you can collect one emerald and keep 0.20 on your balance. The customer pays the usual price. Your own trades and player shop sales don't count.

| I want to… | Command |
| --- | --- |
| Check my balance | `/bmtrades balance` |
| See who traded and what they bought | `/bmtrades history` |
| See how much each Home has earned | `/bmtrades earnings` |
| Collect whole emeralds that fit in my inventory | `/bmtrades collect` |

History shows five rows at a time. Repeated purchases can share a row. Hover over it for details. Click **Older** for the next page or run `/bmtrades history` again to see new purchases.
