package com.dirtypeanut.tradedirectory;

import java.util.*;
import static com.dirtypeanut.tradedirectory.Directory.*;

/** Built off the tick thread from the public feed, never the private last-seen cache. */
final class TradeSearch {
    record Origin(String world, int x, int y, int z) {}
    record Merchant(Entry entry, String home, String title) {
        double distance(Origin origin) {
            return origin != null && entry.map().equals(origin.world())
                ? Math.hypot(Math.hypot((double)entry.x()-origin.x(), (double)entry.z()-origin.z()), (double)entry.y()-origin.y())
                : Double.POSITIVE_INFINITY;
        }
    }
    enum Stock { AVAILABLE, UNKNOWN, SOLD_OUT, CLOSED }
    static Stock stock(Entry e, Offer o) {
        if (!e.open()) return Stock.CLOSED;
        if (o == null) return Stock.AVAILABLE;
        if (e.seen() == 0 || o.soldOut() == null) return Stock.UNKNOWN;
        return o.soldOut() ? Stock.SOLD_OUT : Stock.AVAILABLE;
    }
    record Hit(Merchant merchant, Offer offer, double distance, Stock stock, int group, double cost) {}
    private record Row(Merchant merchant, Offer offer, String get, List<String> pay, String all,
                       int group, double cost) {}
    private final Map<String,Entry> published = new HashMap<>();
    Entry entry(String key) { return published.get(key); }
    private final List<Row> rows = new ArrayList<>();
    private final List<Merchant> merchants = new ArrayList<>();
    private final SortedSet<String> buy = new TreeSet<>(), sell = new TreeSet<>(), any = new TreeSet<>();

    private record PriceGroup(boolean selling, Item product, Item currency, List<Item> extra) {}

    record Counts(int villagers,int shops) {}
    private final Map<Home,Counts> counts = new HashMap<>();
    Counts counts(Home home) { return counts.get(home); }

    TradeSearch(Snapshot feed) {
        for (Home home : feed.homes()) counts.put(home,new Counts(0,0));
        Map<PriceGroup,Integer> groups = new LinkedHashMap<>();
        for (Entry e : feed.entries()) {
            Home area = feed.homes().stream().filter(h -> Directory.contains(h,e)).findFirst().orElse(null);
            String home = area==null ? "" : area.label();
            if (area!=null) counts.computeIfPresent(area,(h,c) -> e.kind().equals("Villager")
                ? new Counts(c.villagers()+1,c.shops()) : new Counts(c.villagers(),c.shops()+1));
            String title = (e.owner().isBlank() ? "" : e.owner()+" / ")+(e.name().isBlank() ? e.kind() : e.name());
            var merchant = new Merchant(e,home,title);
            merchants.add(merchant);
            published.put(e.key(),e);
            if (e.kind().equals("Villager")) suggest(any,e.name());
            Item base = e.kind().equals("Villager") ? new Item("emerald",1,"Emerald",List.of()) : feed.baseCurrency();
            if (base != null) base = base.amount(1).stockKey();
            String source = normalize(home+" "+title+" "+e.kind()+" "+e.map());
            for (Offer offer : e.offers()) {
                String get = index(buy,offer.get());
                var pay = offer.pay().stream().map(i -> index(sell,i)).toList();
                String all = source+" "+get+" "+String.join(" ",pay);
                // Compare unit prices only within the same product, currency and extra requirements.
                var other = new ArrayList<Item>();
                long amount = 0;
                for (Item item : offer.pay()) {
                    int unit = unit(e,item);
                    if (unit > 0) amount += (long)unit*item.count();
                    else other.add(item.stockKey());
                }
                PriceGroup key;
                double cost = 0;
                Item result = offer.get().amount(1).stockKey();
                if (amount > 0) {
                    // Identical extra ingredients per trade can cost different amounts per item.
                    key = new PriceGroup(false,other.isEmpty()?result:offer.get().stockKey(),base,other);
                    cost = (double)amount/offer.get().count();
                } else if (unit(e,offer.get()) > 0 && offer.pay().size()==1) {
                    // More currency per item is better for a player selling to a merchant.
                    Item input = offer.pay().getFirst();
                    key = new PriceGroup(true,input.amount(1).stockKey(),base,List.of());
                    cost = -(double)unit(e,offer.get())*offer.get().count()/input.count();
                } else key = new PriceGroup(false,result,null,other);
                int group = groups.computeIfAbsent(key,ignored -> groups.size());
                rows.add(new Row(merchant,offer,get,pay,all,group,cost));
            }
        }
        any.addAll(buy);
        any.addAll(sell);
    }

    private static int unit(Entry e, Item item) {
        return e.kind().equals("Villager") ? (item.id().equals("emerald") ? 1 : 0) : item.value();
    }
    private static final java.util.regex.Pattern SUGGESTION = java.util.regex.Pattern.compile("[a-z0-9_]{1,80}");
    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replace('_',' ').strip();
    }
    private static void suggest(Set<String> options,String value) {
        String word = normalize(value).replace(' ','_');
        if (SUGGESTION.matcher(word).matches()) options.add(word);
    }
    private static String index(Set<String> options, Item item) {
        suggest(options,item.id());
        suggest(options,item.name());
        for (String info : item.info()) suggest(options,info.replaceFirst(" [0-9]+( .*)?$",""));
        return normalize(item.id()+" "+item.name()+" "+String.join(" ",item.info())).replaceAll("\\s+"," ");
    }
    List<String> suggest(String action,String prefix) {
        var options = switch (action) {
            case "buy" -> buy;
            case "sell" -> sell;
            default -> any;
        };
        String start = prefix.toLowerCase(Locale.ROOT);
        return options.tailSet(start).stream().takeWhile(s -> s.startsWith(start)).limit(40).toList();
    }
    private static boolean matches(String source,String[] words) {
        for (String word : words) {
            if (word.isEmpty()) return false;
            int pos = source.indexOf(word);
            if (Character.isDigit(word.charAt(word.length()-1))) {
                while (pos >= 0) {
                    int end = pos+word.length();
                    if ((end==source.length() || !Character.isDigit(source.charAt(end)))
                            && (!Character.isDigit(word.charAt(0)) || pos==0 || !Character.isDigit(source.charAt(pos-1)))) break;
                    pos = source.indexOf(word,pos+1);
                }
            }
            if (pos<0) return false;
        }
        return true;
    }
    static boolean sameItem(Item a, Item b) {
        return a.id().equals(b.id()) && a.name().equals(b.name())
            && Objects.equals(a.model(),b.model()) && Objects.equals(a.tint(),b.tint())
            && (a.info().equals(b.info()) || a.info().stream().sorted().toList().equals(b.info().stream().sorted().toList()));
    }
    List<Hit> find(String action,String query,Item held,Origin origin) {
        var hits = new ArrayList<Hit>();
        if (action.equals("browse")) {
            for (var merchant : merchants) {
                double distance = merchant.distance(origin);
                if (Double.isFinite(distance))
                    hits.add(new Hit(merchant,null,distance,stock(merchant.entry(),null),0,0));
            }
            hits.sort(Comparator.comparingDouble(Hit::distance).thenComparing(h -> h.merchant().entry().key()));
            return hits;
        }
        // Keep a numeric level attached to its enchantment. Efficiency 4 plus Sharpness 5
        // must not match "efficiency 5".
        String[] words = normalize(query).replaceAll("\\s+"," ").split(" (?![0-9]+(?: |$))");
        for (Row row : rows) {
            boolean match = switch (action) {
                case "buy" -> held == null ? matches(row.get(),words) : sameItem(held,row.offer().get());
                case "sell" -> held == null ? row.pay().stream().anyMatch(p -> matches(p,words))
                    : row.offer().pay().stream().anyMatch(p -> sameItem(held,p));
                default -> matches(row.all(),words);
            };
            if (match) hits.add(new Hit(row.merchant(),row.offer(),row.merchant().distance(origin),
                stock(row.merchant().entry(),row.offer()),row.group(),row.cost()));
        }
        hits.sort(Comparator.comparing(Hit::stock).thenComparingInt(Hit::group)
            .thenComparingDouble(Hit::cost).thenComparingDouble(Hit::distance)
            .thenComparing(h -> h.merchant().entry().key()));
        return hits;
    }
}
