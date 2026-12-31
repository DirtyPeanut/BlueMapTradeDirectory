package com.dirtypeanut.tradedirectory;

import java.lang.reflect.Proxy;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static com.dirtypeanut.tradedirectory.Directory.*;
import static com.dirtypeanut.tradedirectory.TradeSearch.*;
import static org.junit.jupiter.api.Assertions.*;

class TradeSearchTest {
    private final Item emerald = new Item("emerald",1,"Emerald",List.of());
    private final Item book = new Item("book",1,"Book",List.of());
    private final Item mending = new Item("enchanted_book",1,"Enchanted Book",List.of("Mending 1"));
    private final Origin origin = new Origin("world",0,65,0);

    private Entry villager(int x,int price) {
        var offer = new Offer(List.of(emerald.amount(price),book),mending,false);
        return new Entry("v"+x,"Villager","Librarian","","world",x,65,0,true,100,List.of(offer));
    }
    private TradeSearch index(Entry... entries) {
        return new TradeSearch(new Snapshot(100,List.of(entries),List.of(new Home("world",0,0,0,"Market",64)),true,15,emerald));
    }
    @Test void differentExtraCostsPerProductAreNeverRankedTogether() {
        var first = villager(1,12);
        var second = new Entry("v2","Villager","Librarian","","world",2,65,0,true,100,
            List.of(new Offer(List.of(emerald.amount(24),book),mending.amount(2),false)));
        var search = index(first,second);
        var hits = search.find("buy","mending",null,origin);
        assertEquals(2,hits.size());
        assertNotEquals(hits.getFirst().group(),hits.getLast().group());
        assertSame(first,search.entry("v1"));
        assertNull(search.entry("unpublished"));
    }

    @Test void homeListIsPrivateAndCountsPublishedMerchantsByLocation() {
        var id = UUID.randomUUID();
        var a = new SignRecord("world",0,0,0,"FRONT",id,"Sam","Market","a",Kind.HOME);
        var b = new SignRecord("nether",0,0,0,"FRONT",UUID.randomUUID(),"Sam","Market","b",Kind.HOME);
        assertEquals(List.of(a.home(64)),TradeChat.owned(List.of(a,b),id,64));
        var shop = new Entry("s","Selling","Books","","world",8,70,0,false,1,List.of());
        var index = new TradeSearch(new Snapshot(100,List.of(shop,villager(64,4),villager(65,5)),
            List.of(a.home(64),b.home(64)),true,15,emerald));
        assertEquals(new Counts(1,1),index.counts(a.home(64)));
        assertEquals(new Counts(0,0),index.counts(b.home(64)));
        assertNull(index.counts(a.home(32)));
        assertEquals(new TradeChat.Request("homes",2),TradeChat.Request.parse(new String[]{"list","homes","--page","2"}));
    }

    @Test void searchAndCompletionRespectDirectionAndPublishedData() {
        var all = List.of(villager(25,12),new Entry("v2","Villager","Farmer","","world",80,0,0,true,100,
            List.of(new Offer(List.of(new Item("carrot",1,"Carrot",List.of())),emerald,false))));
        var publicOnly = all.stream().filter(e -> publish(e,List.of(new Home("world",0,0,0,"Market",64)),false,true)).toList();
        var search = index(publicOnly.toArray(Entry[]::new));
        assertEquals(1,search.find("search","MARKET librarian mending",null,origin).size());
        assertEquals(1,search.find("buy","enchanted_book",null,origin).size());
        assertTrue(search.find("sell","mending",null,origin).isEmpty());
        assertTrue(search.find("sell","carrot",null,origin).isEmpty());
        assertEquals(1,search.find("sell","",emerald.amount(64),origin).size());
        assertTrue(search.find("buy","",book,origin).isEmpty());
        assertEquals(1,search.find("buy","",mending,origin).size());
        assertEquals(List.of("mending"),search.suggest("buy","Mend"));
        assertEquals(List.of("librarian"),search.suggest("search","lib"));
        assertTrue(search.suggest("search","farm").isEmpty());
        assertTrue(search.suggest("sell","car").isEmpty());
    }

    @Test void priceThenDistanceAndWorld() {
        var other = new Entry("v3","Villager","Librarian","","nether",0,0,0,true,10,villager(0,12).offers());
        var search = index(villager(1,18),other,villager(20,12),villager(8,12));
        var hits = search.find("buy","mending 1",null,origin);
        assertEquals(List.of("v8","v20","v3","v1"),hits.stream().map(h->h.merchant().entry().key()).toList());
        assertTrue(Double.isInfinite(hits.get(2).distance()));
        assertEquals(List.of(1,8,20),search.find("browse","",null,origin).stream().map(h->h.merchant().entry().x()).toList());
    }

    @Test void pricesUseConfiguredDenominationsAndQuantity() {
        var high = new Item("gold_block",1,"Gold Block",List.of(),9);
        var low = new Item("gold_ingot",1,"Gold",List.of(),1);
        var offers = List.of(new Offer(List.of(high,low.amount(2)),book,false),
            new Offer(List.of(low.amount(16)),book.amount(2),false),
            new Offer(List.of(low),book,true),new Offer(List.of(low),book,null),
            new Offer(List.of(book.amount(2)),low.amount(4),false),
            new Offer(List.of(book.amount(3)),high,false));
        var shop = new Entry("s","Selling","Bookstore","Sam","world",1,0,0,true,10,offers);
        var search = new TradeSearch(new Snapshot(100,List.of(shop),List.of(),true,15,low));
        var hits = search.find("buy","book",null,origin);
        assertEquals(List.of(8.0,11.0,1.0,1.0),hits.stream().map(Hit::cost).toList());
        assertEquals(Stock.UNKNOWN,hits.get(2).stock());
        assertEquals(Stock.SOLD_OUT,hits.get(3).stock());
        assertEquals(List.of(-3.0,-2.0),search.find("sell","book",null,origin).stream().map(Hit::cost).toList());
        assertEquals(Stock.CLOSED,stock(new Entry("s","Selling","","","world",0,0,0,false,0,offers),offers.getFirst()));
    }

    private Settings settings() {
        var config = new YamlConfiguration();
        config.set("worlds",List.of("world"));
        config.set("web.public-url","https://example.org/maps/");
        config.set("map-ids.world","map 1");
        return Settings.read(config);
    }

    private CommandSender sender(List<Object> messages,String... nodes) {
        return (CommandSender)Proxy.newProxyInstance(getClass().getClassLoader(),new Class<?>[]{CommandSender.class},
            (proxy,method,args)->switch(method.getName()) {
                case "hasPermission" -> List.of(nodes).contains(args[0]);
                case "sendMessage" -> { messages.add(args[0]); yield null; }
                default -> throw new AssertionError(method);
            });
    }
    private static void execute(CommandSender sender,String action,String[] args,Settings settings,
                                TradeSearch index,boolean commissions) {
        TradeChat.execute(sender,action,args,settings,index,commissions,
            lookup -> TradeChat.results(sender,settings,lookup,lookup.run(index),hit -> Component.empty()));
    }
    @Test void paginationKeepsLevelsAndLinksToMerchant() {
        assertEquals("efficiency 5",TradeChat.Request.parse("buy efficiency 5 --page 2".split(" ")).query());
        assertNull(TradeChat.Request.parse("search book --page 0".split(" ")));
        assertNull(TradeChat.Request.parse("search book --page 2147483648".split(" ")));
        var messages = new ArrayList<>();
        var sender = sender(messages,"tradedirectory.use");
        var search = index(villager(1,12),villager(2,12),villager(3,12),villager(4,12),villager(5,12),villager(6,12));
        execute(sender,"buy",new String[]{"buy","mending"},settings(),search,false);
        assertEquals(7,messages.size());
        Component line = (Component)messages.get(1);
        assertEquals(ClickEvent.openUrl("https://example.org/maps/#map%201:1:65:0:85:0:0:0:0:flat"),line.clickEvent());
        assertNotNull(line.hoverEvent());
        assertTrue(PlainTextComponentSerializer.plainText().serialize(line).contains("12× Emerald + Book → Mending 1"));
        assertEquals(ClickEvent.runCommand("/bmtrades buy mending --page 2"),((Component)messages.getLast()).children().getFirst().clickEvent());
        messages.clear();
        execute(sender,"buy","buy mending --page 2".split(" "),settings(),search,false);
        assertEquals(3,messages.size());
    }
    @Test void personalCommandsDoNotDependOnEarningOrAuditAccess() {
        assertEquals(List.of("collect","earnings","history","status"),
            Commissions.actions(true,"tradedirectory.use"::equals));
        assertEquals(List.of("audit"),Commissions.actions(true,"tradedirectory.commission.audit"::equals));
        assertTrue(Commissions.actions(false,"tradedirectory.use"::equals).isEmpty());
        assertTrue(Commissions.actions(true,"tradedirectory.commission"::equals).isEmpty());
    }

    @Test void statusReloadAndAuditAreIndependent() {
        var messages = new ArrayList<>();
        var retired = sender(messages,"tradedirectory.admin","tradedirectory.commission.admin");
        var status = sender(messages,"tradedirectory.status");
        var reload = sender(messages,"tradedirectory.reload");
        var auditor = sender(messages,"tradedirectory.commission.audit");
        for (var subject : List.of(retired,status,reload,auditor)) {
            assertEquals(subject==status, TradeChat.permitted(subject,"status"));
            assertEquals(subject==reload, TradeChat.permitted(subject,"reload"));
            assertEquals(subject==auditor, Commissions.actions(subject).contains("audit"));
            assertTrue(TradeChat.complete(subject,new String[]{"search",""},index(villager(1,1)),true).isEmpty());
        }
        assertEquals(List.of("help"),TradeChat.complete(retired,new String[]{""},null,true));
        assertEquals(List.of("status","help"),TradeChat.complete(status,new String[]{""},null,true));
        assertEquals(List.of("reload","help"),TradeChat.complete(reload,new String[]{""},null,true));
        assertEquals(List.of("commission","help"),TradeChat.complete(auditor,new String[]{""},null,true));
        assertEquals(List.of("help"),TradeChat.complete(auditor,new String[]{""},null,false));
        execute(status,"help",new String[]{"help"},settings(),null,true);
        assertEquals(2,messages.size());
        assertTrue(PlainTextComponentSerializer.plainText().serialize((Component)messages.getLast()).startsWith("status "));
    }

    @Test void permissionsAndCommandTree() {
        var messages = new ArrayList<>();
        var admin = sender(messages,"tradedirectory.reload","tradedirectory.commission.audit");
        assertEquals(List.of("web"),TradeChat.complete(admin,new String[]{"reload","w"},null,false));
        assertEquals(List.of("audit"),TradeChat.complete(admin,new String[]{"commission",""},null,true));
        assertTrue(TradeChat.complete(admin,new String[]{"commission",""},null,false).isEmpty());
        assertTrue(TradeChat.complete(admin,new String[]{"search",""},index(villager(1,1)),true).isEmpty());
        var user = sender(messages,"tradedirectory.use");
        assertEquals(List.of("search","buy","sell","open","help"),TradeChat.complete(user,new String[]{""},null,false));
        assertTrue(TradeChat.complete(user,new String[]{"reload",""},null,true).isEmpty());
        execute(user,"mending",new String[]{"mending"},settings(),null,false);
        assertEquals("Unknown action. Use /bmtrades help.",messages.getFirst());
    }
    @Test void levelBelongsToTheNamedEnchantment() {
        var multi = new Item("enchanted_book",1,"Enchanted Book",List.of("Efficiency 4","Sharpness 5"));
        var higher = new Item("enchanted_book",1,"Enchanted Book",List.of("Efficiency 50"));
        var shop = new Entry("s","Selling","Books","Sam","world",1,0,0,true,10,List.of(
            new Offer(List.of(emerald),multi,false),new Offer(List.of(emerald),higher,false)));
        assertTrue(index(shop).find("buy","efficiency 5",null,origin).isEmpty());
        assertEquals(1,index(shop).find("buy","efficiency 4",null,origin).size());
        assertFalse(sameItem(multi,higher));
        assertTrue(sameItem(multi,new Item("enchanted_book",2,"Enchanted Book",List.of("Sharpness 5","Efficiency 4"))));
    }

    @Test void locateAndMapHaveSeparateClickTargets() {
        var search = index(villager(4,38));
        var lookup = new TradeChat.Lookup("search",new TradeChat.Request("mending",1),null,origin);
        var messages = new ArrayList<>();
        var locate = Component.text("[Locate] ").clickEvent(ClickEvent.runCommand("/bmtrades locate example"));
        TradeChat.results(sender(messages,"tradedirectory.use"),settings(),lookup,lookup.run(search),h -> locate);
        var row = (Component)messages.get(1);
        assertEquals(locate,row.children().getFirst());
        assertEquals(ClickEvent.Action.OPEN_URL,row.children().getLast().clickEvent().action());
        assertEquals("[Locate] 38× Emerald + Book → Mending 1  4m",PlainTextComponentSerializer.plainText().serialize(row));
        var above = search.find("browse","",null,new Origin("world",4,98,0)).getFirst();
        assertEquals(33,above.distance());
        assertTrue(PlainTextComponentSerializer.plainText().serialize(TradeChat.render(above,settings())).contains("Market"));
    }

    @Test void noPublicUrlStillShowsTradeAndCoordinates() {
        var config = new YamlConfiguration();
        config.set("worlds",List.of("world"));
        var search = index(villager(17,15));
        var hit = search.find("search","mending",null,origin).getFirst();
        var row = TradeChat.render(hit,Settings.read(config));
        assertNull(row.clickEvent());
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(row).endsWith("  17m"));
        assertFalse(plain.serialize(row).contains("Market"));
        assertTrue(plain.serialize((Component)row.hoverEvent().value()).contains("Market"));
        assertTrue(plain.serialize((Component)row.hoverEvent().value()).contains("world 17, 65, 0"));
        assertTrue(search.find("browse","",null,new Origin("nether",0,65,0)).isEmpty());
    }

    @Test void stockAndWebCommands() {
        var userMessages = new ArrayList<>();
        var user = sender(userMessages,"tradedirectory.use");
        execute(user,"open",new String[]{"open","enchanted_book"},settings(),null,false);
        assertEquals(ClickEvent.openUrl("https://example.org/maps/tradedirectory/trades.html?q=enchanted+book"),
            ((Component)userMessages.getFirst()).clickEvent());
        for (String legacy : List.of("web","balance","earnings","history","collect","revoke")) {
            execute(user,legacy,new String[]{legacy},settings(),null,true);
            assertEquals("Unknown action. Use /bmtrades help.",userMessages.getLast());
        }
        assertTrue(TradeChat.complete(user,new String[]{"commission","revoke"},null,true).isEmpty());
        assertNull(TradeChat.Request.parse("buy diamond --page 3 extra".split(" ")));
        assertNull(TradeChat.Request.parse("buy ___".split(" ")));
    }
    @Test void longInputsCannotHideTheResultOrSecondCost() {
        var named = new Item("paper",3,"Voucher ".repeat(20),List.of());
        var custom = new Item("enchanted_book",1,"Lucky Book",List.of("Mending 1"));
        var shop = new Entry("s","Trading","Shop","Sam","world",5,64,7,true,100,
            List.of(new Offer(List.of(named,book),custom,false)));
        var hit = index(shop).find("buy","mending",null,origin).getFirst();
        var row = TradeChat.render(hit,settings());
        var plain = PlainTextComponentSerializer.plainText();
        assertTrue(plain.serialize(row).contains(" + Book → Lucky Book (Mending 1)"));
        assertTrue(plain.serialize((Component)row.hoverEvent().value()).contains("Voucher ".repeat(15)));
        var nearby = index(shop).find("browse","",null,origin).getFirst();
        var merchant = TradeChat.render(nearby,settings());
        assertTrue(plain.serialize(merchant).endsWith("1 trade  9m"));
        assertTrue(plain.serialize((Component)merchant.hoverEvent().value()).contains("Market"));
        assertNull(TradeChat.Request.parse("open carrot --page 2".split(" ")));
    }
}
