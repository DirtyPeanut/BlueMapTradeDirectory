package com.dirtypeanut.tradedirectory;
import java.nio.file.*;
import java.util.List;
import com.google.gson.Gson;
public class Checks {
    static final class TestStore implements WaypointStore {
        final java.util.Map<String,Point> points=new java.util.LinkedHashMap<>();
        int broadcasts,serial;
        boolean fail;
        public List<Existing> owned(){
            return points.entrySet().stream().map(e->new Existing(e.getKey(),e.getValue())).toList();
        }
        public void create(Point p){points.put("id"+(++serial),p);}
        public void update(String id,Point p){points.put(id,p);}
        public void remove(String id){points.remove(id);}
        public void broadcast() throws java.io.IOException{
            if(fail)throw new java.io.IOException("simulated broadcast failure");
            broadcasts++;
        }
    }
    static void checkHomeSync(Directory.Home h)throws Exception{
        try(var config=Checks.class.getResourceAsStream("/config.yml")){
            var yaml=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                new java.io.InputStreamReader(config,java.nio.charset.StandardCharsets.UTF_8));
            if(yaml.getBoolean("journey-map.enabled")||yaml.contains("home-radius")||yaml.getInt("grouping-radius")!=64||yaml.getBoolean("commissions.enabled"))
                throw new AssertionError("Packaged Home defaults");
        }
        var nether=new Directory.Home("world_nether",h.x(),h.y(),h.z(),h.label(),128);
        var end=new Directory.Home("world_the_end",h.x(),h.y(),h.z(),h.label(),128);
        var dimensions=java.util.Map.of("world","minecraft:overworld","world_nether","minecraft:the_nether",
            "world_the_end","minecraft:the_end");
        var homeList=List.of(h,nether,end);
        var points=Directory.homePoints(homeList,dimensions.keySet(),dimensions);
        if(!points.stream().allMatch(p -> "G-Homes".equals(p.group())))throw new AssertionError("Home group");
        if(points.size()!=3||points.stream().map(WaypointStore.Point::key).distinct().count()!=3||
            !points.stream().map(WaypointStore.Point::dimension).toList().equals(
                List.of("minecraft:overworld","minecraft:the_nether","minecraft:the_end")))
            throw new AssertionError("Dimension isolation");
        if(!points.getFirst().equals(new WaypointStore.Point("home:world:12:70:-30","Manor (Steve)",
                "128 block radius","minecraft:overworld",12,70,-30)))throw new AssertionError("Public Home details");
        if(!points.stream().allMatch(p->"journeymap:textures/waypoint/icon/waypoint-house-1.png".equals(p.icon())))
            throw new AssertionError("Home icon");
        var available=Directory.homePoints(homeList,java.util.Set.of("world","world_the_end"),
            java.util.Map.of("world","minecraft:overworld","world_nether","minecraft:the_nether"));
        if(!available.equals(List.of(points.getFirst())))throw new AssertionError("Unpublished map or unloaded world");
        var sync=new WaypointSync();
        var store=new TestStore();
        if(!sync.apply(store,points)||sync.apply(store,points)||store.broadcasts!=1)
            throw new AssertionError("Unexpected repeat broadcasts");
        var restarted=new WaypointSync();
        int[] checks={0};
        if(restarted.apply(store,points,()->checks[0]++)||restarted.apply(store,points,()->checks[0]++)
                ||checks[0]!=1||store.broadcasts!=1)throw new AssertionError("Initialize online players once after restart");
        var home=points.getFirst();
        store.points.put("id1",new WaypointStore.Point(home.key(),home.name(),home.description(),home.dimension(),
            home.x(),home.y(),home.z(),"",null,null));
        if(!sync.apply(store,points)||!home.equals(store.points.get("id1"))||sync.apply(store,points)
                ||store.broadcasts!=2||store.serial!=3)throw new AssertionError("Upgrade icon in place exactly once");
        var renamed=Directory.homePoints(List.of(new Directory.Home(h.map(),h.x(),h.y(),h.z(),"New name",256)),
            dimensions.keySet(),dimensions);
        if(!sync.apply(store,renamed)||!store.points.equals(java.util.Map.of("id1",renamed.getFirst())))
            throw new AssertionError("Rename must retain ID and stale Homes must disappear");
        store.fail=true;
        try{sync.apply(store,List.of());throw new AssertionError("Expected failed broadcast");}
        catch(java.io.IOException expected){}
        store.fail=false;
        if(!store.points.isEmpty()||!sync.apply(store,List.of())||sync.apply(store,List.of())||store.broadcasts!=4)
            throw new AssertionError("Disabled sync cleanup and broadcast recovery");
        System.out.println("PASS Home sync defaults, dimensions, publication, icon upgrade, renames, cleanup and retries");
    }
    @org.junit.jupiter.api.Test void glintRules(){
        for(boolean enchanted:new boolean[]{false,true})for(boolean tracked:new boolean[]{false,true}){
            org.junit.jupiter.api.Assertions.assertTrue(Directory.glint(true,enchanted,tracked));
            org.junit.jupiter.api.Assertions.assertFalse(Directory.glint(false,enchanted,tracked));
            org.junit.jupiter.api.Assertions.assertEquals(enchanted||tracked,Directory.glint(null,enchanted,tracked));
        }
        var item=new Directory.Item("brick",1,"Custom",List.of(),0,"potion",0x44aaff,true);
        org.junit.jupiter.api.Assertions.assertTrue(item.amount(3).currency(9).glint());
    }
    @org.junit.jupiter.api.Test void publicationScope(){
        var worlds=java.util.Map.of("survival","overworld","hidden","private");
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of("survival"),
            Directory.activeWorlds(worlds,List.of("overworld","hidden")));
        org.junit.jupiter.api.Assertions.assertTrue(Directory.activeWorlds(worlds,List.of()).isEmpty());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            ()->Directory.readEntries("{\"entries\":[{}]}"));
    }
    @org.junit.jupiter.api.Test void settings(){
        var config=new org.bukkit.configuration.file.YamlConfiguration();
        config.set("worlds",List.of("survival"));
        config.set("map-ids.survival","overworld");
        config.set("web.public-url","https://example.org/map");
        var defaults=Settings.read(config);
        org.junit.jupiter.api.Assertions.assertEquals("overworld",defaults.maps().get("survival"));
        org.junit.jupiter.api.Assertions.assertFalse(defaults.journey());
        org.junit.jupiter.api.Assertions.assertTrue(defaults.villagersOnly());
        org.junit.jupiter.api.Assertions.assertFalse(defaults.shopsOnly());
        org.junit.jupiter.api.Assertions.assertEquals("https://example.org/map/tradedirectory/trades.html?q=a+%26+b",defaults.search("a & b"));
        config.set("require-home","yes");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,()->Settings.read(config));
        config.set("require-home",null);
        config.set("require-home.villagers","maybe");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,()->Settings.read(config));
    }
    @org.junit.jupiter.api.Test public void directoryChecks()throws Exception {
        var defaults=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
            new java.io.InputStreamReader(Checks.class.getResourceAsStream("/config.yml")));
        var plugin=org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
            new java.io.InputStreamReader(Checks.class.getResourceAsStream("/plugin.yml")));
        org.junit.jupiter.api.Assertions.assertEquals("BlueMapTradeDirectory",plugin.getString("name"));
        var old=new org.bukkit.configuration.file.YamlConfiguration();
        old.setDefaults(defaults);
        if(!defaults.isBoolean("require-home.player-shops")||!defaults.isBoolean("require-home.villagers")
            ||old.getBoolean("require-home.player-shops")||!old.getBoolean("require-home.villagers")
            ||!"op".equals(plugin.getString("permissions."+Identity.ID+".home.default")))
            throw new AssertionError("Wrong publication defaults");
        old.set("require-home.villagers",false);
        if(old.getBoolean("require-home.villagers"))throw new AssertionError("Ignored explicit setting");
        System.out.println("PASS packaged permissions, fresh defaults and upgrade overrides");
        if(!Directory.DURATION_BONUS.toString().equals("auraskills:duration_bonus"))throw new AssertionError("bonus key");
        if(!Directory.duration(9600,288).equals("8:14")||!Directory.duration(9600,0).equals("8:00")
            ||!Directory.duration(1199,1).equals("1:00")||!Directory.duration(-1,288).equals("∞"))
            throw new AssertionError("potion duration");
        System.out.println("PASS AuraSkills key, 8:14 enhanced, 8:00 vanilla, tick rounding and infinite effects");
        if(Directory.locked(0,1)||!Directory.locked(1,1)||!Directory.locked(0,2))throw new AssertionError("lock");
        if(!Directory.escape("<a>&").equals("&lt;a&gt;&amp;"))throw new AssertionError("escape");
        var gem=new Directory.Item("diamond",1,"Diamond",List.of(),1);
        var block=new Directory.Item("gold_block",1,"Gold",List.of(),9);
        var price=new Directory.Price(gem,64,block,64,20);
        if(!price.split(20).equals(List.of(gem.amount(20)))||
            !price.split(31).equals(List.of(gem.amount(4),block.amount(3)))||
            !new Directory.Price(gem,64,null,0,0).split(31).equals(List.of(gem.amount(31)))||
            !new Directory.Price(gem,64,block.currency(5),2,9).split(19).equals(List.of(gem.amount(9),block.currency(5).amount(2))))
            throw new AssertionError("configured currency");
        for(int value=1;value<=640;value++){
            int total=0;
            for(var it:price.split(value)){
                if(it.count()>64||it.count()<1)throw new AssertionError("stack");
                total+=it.count()*it.value();
            }
            if(total!=value)throw new AssertionError("total");
        }
        var offer=new Directory.Offer(List.of(gem.amount(12)),new Directory.Item("enchanted_book",1,"Book",List.of("Mending 1")),false);
        var entry=new Directory.Entry("v1","Villager","Librarian","","world",0,64,0,true,1234,List.of(offer));
        if(Directory.tag(" [HoMe] ","[Home]")!=Directory.Kind.HOME||Directory.tag("[Home] extra","[Home]")!=null)throw new AssertionError("tag");
        for(String[] lines:new String[][]{{"Peanut Manor East"," Peanut "," Manor","East "},{"Peanut East","Peanut","  ","East"},{"East","","","East"},{"","","",""}}){
            var name=Directory.signTitle(i->net.kyori.adventure.text.Component.text(lines[i]));
            if(!name.equals(lines[0]))throw new AssertionError("Home title: "+name);
        }
        System.out.println("PASS multi-line Home names, whitespace and blank lines");
        var s=new Directory.SignRecord("world",12,70,-30,"FRONT",java.util.UUID.randomUUID(),"Steve","Manor","private-token",Directory.Kind.HOME);
        var json=new Gson();
        var legacy=json.toJsonTree(s).getAsJsonObject();
        legacy.remove("kind");
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,()->json.fromJson(legacy,Directory.SignRecord.class));
        for(String tag:List.of("[POI]","[Village]","[Pin:Farm]","[Line:Rail]","[Area:Park]","[Volume:Mine]")){
            if(Directory.tag(tag,"[Home]")!=null)throw new AssertionError("unexpected Trades tag "+tag);
        }
        if(!Directory.homes(List.of(s),64).equals(List.of(s.home(64))))throw new AssertionError("homes");
        var registry=new java.util.LinkedHashMap<String,Directory.SignRecord>();
        registry.put("prior",s);
        var folder=Files.createTempDirectory("home-commit");
        var path=folder.resolve("homes.json");
        try{
            try{
                Directory.commitHome(folder.resolve("missing/homes.json"),registry,"next",s,()->{
                    throw new AssertionError("block updated before storage");
                });
                throw new AssertionError("expected disk failure");
            }catch(java.io.IOException expected){}
            if(registry.size()!=1)throw new AssertionError("uncommitted home published");
            if(Directory.commitHome(path,registry,"next",s,()->false))throw new AssertionError("block refused");
            if(registry.size()!=1||json.fromJson(Files.readString(path),Directory.SignRecord[].class).length!=1)
                throw new AssertionError("lost previous home on rollback");
            if(!Directory.commitHome(path,registry,"next",s,()->true)||registry.size()!=2
                    ||json.fromJson(Files.readString(path),Directory.SignRecord[].class).length!=2)
                throw new AssertionError("retry failed");
            System.out.println("PASS Home write failure, token rollback and recovery");
        }finally{Files.deleteIfExists(path);Files.deleteIfExists(folder);}
        var h=s.home(128);
        checkHomeSync(h);
        if(!h.label().equals("Manor (Steve)")||!s.equals(new Gson().fromJson(new Gson().toJson(s),Directory.SignRecord.class)))throw new AssertionError("registry");
        var pins=new de.bluecolored.bluemap.api.markers.MarkerSet("Homes");
        var areas=new de.bluecolored.bluemap.api.markers.MarkerSet("Home areas");
        Directory.homeMarkers(h,pins,areas,Identity.ROOT);
        if(pins.getMarkers().size()!=1||areas.getMarkers().size()!=1)throw new AssertionError("markers");
        var boundary=new Directory.Home("world",128,-300,0,"Market",128);
        var distant=new Directory.Home("world",129,64,0,"Other",128);
        var nativeOrder=new Directory.Offer(List.of(block.amount(3),gem.amount(4)),offer.get(),true);
        if(!nativeOrder.pay().equals(price.split(31)))throw new AssertionError("native currency order");
        var unknown=new Directory.Offer(offer.pay(),offer.get(),null);
        var sold=new Directory.Offer(offer.pay(),offer.get(),true);
        var shop=new Directory.Entry("s1","Selling","","","world",0,64,0,true,1,List.of(sold));
        if(!Directory.publish(entry,List.of(boundary),false,true)||Directory.publish(entry,List.of(distant),false,true)
            ||Directory.publish(shop,List.of(),true,false)||!Directory.publish(shop,List.of(),false,true)
            ||Directory.publish(entry,List.of(new Directory.Home("nether",0,0,0,"",128)),false,true))
            throw new AssertionError("Home publication");
        if(!Directory.restoreStock(List.of(unknown),shop).equals(List.of(sold))
            ||Directory.restoreStock(List.of(new Directory.Offer(price.split(31),offer.get(),null)),shop).get(0).soldOut()!=null)
            throw new AssertionError("stale stock");
        var before=new Directory.Offer(List.of(block.amount(3).currency(0),gem.amount(4).currency(0)),offer.get(),true);
        var after=new Directory.Offer(price.split(31),offer.get(),null);
        if(!Directory.sameTrade(before,after)||Directory.sameTrade(before,unknown))
            throw new AssertionError("stock migration");
        System.out.println("PASS Home publication, stock matching and custom currencies");
        var snap=new Directory.Snapshot(1234,List.of(entry),List.of(h));
        if(new Gson().toJson(snap).contains("private-token")||new Gson().toJson(snap).contains(s.owner().toString()))throw new AssertionError("private data");
        System.out.println("PASS Home tags, saved signs, public feed, BlueMap pin and boundary");
        var layers=new java.util.HashMap<String,de.bluecolored.bluemap.api.markers.MarkerSet>();
        var custom=new MarkerLayers("community");
        if(!custom.priorities().keySet().equals(java.util.Set.of("community-homes","community-home-areas","community-shops","community-villagers")))
            throw new AssertionError("custom layer IDs");
        try { new MarkerLayers("../bad"); throw new AssertionError("invalid namespace accepted"); }
        catch(IllegalArgumentException expected) {}
        var ids=List.of("spawn",Identity.ROOT+"-homes",Identity.ROOT+"-home-areas",Identity.ROOT+"-shops",
            Identity.ROOT+"-villagers","nether_portals","signs","bmsm-category-art","unrelated");
        for(String id:ids)layers.put(id,new de.bluecolored.bluemap.api.markers.MarkerSet(id));
        layers.get("bmsm-category-art").setSorting(100);
        layers.get("signs").setDefaultHidden(true);
        new MarkerLayers(Identity.ID).orderLayers(layers,java.util.Map.of());
        if(!ids.stream().map(id->layers.get(id).getSorting()).toList().equals(List.of(0,20,21,30,31,0,0,100,0)))
            throw new AssertionError("layer order");
        new MarkerLayers(Identity.ID).orderLayers(java.util.Map.of(),java.util.Map.of());
        System.out.println("PASS fixed layer order and independent player categories");
        var dest=Files.createTempFile("trades-test-",".json");
        try{
            Gson gson=new Gson();
            Directory.atomic(dest,gson.toJson(snap).getBytes());
            if(!snap.equals(gson.fromJson(Files.readString(dest),Directory.Snapshot.class)))throw new AssertionError("cache");
        }finally{Files.deleteIfExists(dest);}
        System.out.println("PASS lock predicate, marker escaping, currency splits, atomic snapshot and cache restore");
    }
}
