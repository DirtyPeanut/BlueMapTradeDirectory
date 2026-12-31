package com.dirtypeanut.tradedirectory;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerQuitEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.format.NamedTextColor.*;
import static com.dirtypeanut.tradedirectory.Directory.*;

/** Main-thread only. Chat links refer to the requesting player's current result page. */
final class MerchantLocator implements Listener {
    static final int RANGE = 32;
    private final Directory plugin;
    private final Map<UUID,Page> pages = new HashMap<>();
    private final Map<UUID,Beacon> active = new HashMap<>();
    private record Beacon(String key,int start) {}
    static final class Page {
        private final int created;
        private final Map<String,String> keys = new HashMap<>();
        Page(int tick) { created = tick; }
        boolean expired(int now) { return now-created >= 1200; }
        String add(String merchant) {
            String token = UUID.randomUUID().toString();
            keys.put(token,merchant);
            return token;
        }
        String lookup(String token,int now) { return expired(now) ? null : keys.get(token); }
    }

    MerchantLocator(Directory plugin) { this.plugin = plugin; }

    @EventHandler public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        pages.remove(id);
        active.remove(id);
    }

    void clear() {
        pages.clear();
        active.clear();
    }

    java.util.function.Function<TradeSearch.Hit,Component> links(Player player) {
        Page page = new Page(Bukkit.getCurrentTick());
        pages.put(player.getUniqueId(),page);
        return hit -> {
            if (!(hit.distance()<=RANGE)) return Component.empty();
            String token = page.add(hit.merchant().entry().key());
            return text("[Locate] ",GREEN)
                .hoverEvent(text("Highlight this merchant for 5 seconds if in sight, or show the listed location."))
                .clickEvent(ClickEvent.runCommand("/bmtrades locate "+token));
        };
    }

    void start(Player player,String[] args) {
        UUID id = player.getUniqueId();
        int now = Bukkit.getCurrentTick();
        Page page = pages.get(id);
        String key = page==null || args.length!=2 ? null : page.lookup(args[1],now);
        if (key==null) {
            player.sendMessage("Click [Locate] on a recent trade result.");
            return;
        }
        Beacon previous = active.get(id);
        if (previous!=null && now-previous.start()<10) return;
        active.remove(id);
        Entry entry = plugin.publishedMerchant(key);
        if (entry==null || !listedNearby(player,entry)) {
            player.sendMessage("Move within 32 blocks and run your search again.");
            return;
        }
        if (pulse(player,key)) active.put(id,new Beacon(key,now));
        else {
            var from = player.getLocation();
            player.sendMessage(text("Last listed: "+entry.x()+", "+entry.y()+", "+entry.z()
                +" ("+direction(entry.x()-from.getBlockX(),entry.y()-from.getBlockY(),entry.z()-from.getBlockZ())+")",GREEN));
        }
    }

    private static boolean listedNearby(Player player,Entry entry) {
        var from = player.getLocation();
        return entry.map().equals(player.getWorld().getName()) && nearby(entry.x()-from.getBlockX(),
            entry.y()-from.getBlockY(),entry.z()-from.getBlockZ());
    }

    static String direction(int dx,int dy,int dz) {
        var steps = new ArrayList<String>();
        if (dx!=0) steps.add(Math.abs(dx)+(dx>0?" east":" west"));
        if (dz!=0) steps.add(Math.abs(dz)+(dz>0?" south":" north"));
        if (dy!=0) steps.add(Math.abs(dy)+(dy>0?" up":" down"));
        return steps.isEmpty() ? "here" : String.join(", ",steps);
    }

    void tick() {
        int now = Bukkit.getCurrentTick();
        pages.values().removeIf(page -> page.expired(now));
        active.entrySet().removeIf(pair -> {
            Beacon beacon = pair.getValue();
            Player player = Bukkit.getPlayer(pair.getKey());
            return now-beacon.start()>=100 || player==null || !pulse(player,beacon.key());
        });
    }

    static boolean nearby(double dx,double dy,double dz) {
        return dx*dx+dy*dy+dz*dz <= RANGE*RANGE;
    }

    private boolean pulse(Player player,String key) {
        Location point = target(player,key);
        if (point==null) return false;
        player.spawnParticle(Particle.HAPPY_VILLAGER,point,5,0.17,0.12,0.17,0);
        return true;
    }

    private Location target(Player player,String key) {
        try {
            return resolve(player,key);
        } catch (RuntimeException | LinkageError ex) {
            // A failed optional provider must not interrupt other players' searches or beacons.
            plugin.warn(new IllegalStateException("Cannot locate merchant",ex));
            return null;
        }
    }

    private Location resolve(Player player,String key) {
        if (!player.isOnline() || player.isDead() || !player.hasPermission("tradedirectory.use")) return null;
        Entry entry = plugin.publishedMerchant(key);
        World world = player.getWorld();
        if (entry==null || key.length()!=37 || !entry.map().equals(world.getName()) || !world.isChunkLoaded(entry.x()>>4,entry.z()>>4)) return null;
        UUID id;
        try { id = UUID.fromString(key.substring(1)); }
        catch (IllegalArgumentException ex) { return null; }
        boolean villager = entry.kind().equals("Villager");
        Location point;
        if (plugin.shops!=null && !Bukkit.getPluginManager().isPluginEnabled("Shopkeepers")) return null;
        if (villager) {
            if (!(world.getEntity(id) instanceof Villager v) || !v.isAdult()
                || !locked(v.getVillagerExperience(),v.getVillagerLevel())
                || (plugin.shops!=null && plugin.shops.isShopkeeper(v))) return null;
            point = visible(player,v);
        } else {
            if (plugin.shops==null) return null;
            point = plugin.shops.visible(player,id,entry);
        }
        if (point==null) return null;
        if ((villager?plugin.villagersOnly:plugin.shopsOnly) && plugin.signs.values().stream().noneMatch(
                h -> covers(h,entry.map(),point.getBlockX(),point.getBlockZ(),plugin.radius))) return null;
        return point;
    }

    static boolean nearby(Player player,Location target) {
        Location from = player.getLocation();
        return target.getWorld()==from.getWorld() && nearby(target.getX()-from.getX(),
            target.getY()-from.getY(),target.getZ()-from.getZ());
    }

    static Location visible(Player player,Entity entity) {
        if (entity==null || !entity.isValid() || !nearby(player,entity.getLocation())
            || !entity.isTrackedBy(player) || !player.canSee(entity)
            || entity instanceof LivingEntity living && living.isInvisible()
            || !player.hasLineOfSight(entity)) return null;
        return entity.getLocation().add(0,entity.getHeight()+0.35,0);
    }
}
