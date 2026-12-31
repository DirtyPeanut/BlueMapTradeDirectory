package com.dirtypeanut.tradedirectory;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Level;
import com.google.gson.Gson;
import com.flowpowered.math.vector.Vector3d;
import de.bluecolored.bluemap.api.*;
import de.bluecolored.bluemap.api.markers.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.Villager;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.persistence.PersistentDataType;

public final class Directory extends JavaPlugin implements Listener {
    record Item(String id, int count, String name, List<String> info,int value,String model,Integer tint,Boolean glint) {
        Item(String id,int count,String name,List<String> info){this(id,count,name,info,0);}
        Item(String id,int count,String name,List<String> info,int value){this(id,count,name,info,value,null,null,null);}
        Item stockKey(){return new Item(id,count,name,info,0,model,tint,null);}
        Item amount(int n){return new Item(id,n,name,info,value,model,tint,glint);}
        Item currency(int unit){return new Item(id,count,name,info,unit,model,tint,glint);}
    }
    record Offer(List<Item> pay, Item get, Boolean soldOut) {
        // Native selling recipes put the higher denomination first.
        Offer {
            if(pay.size()==2&&pay.get(1).value>0&&pay.get(0).value>pay.get(1).value)
                pay=List.of(pay.get(1),pay.get(0));
        }
    }
    record Entry(String key, String kind, String name, String owner, String map,
                 int x, int y, int z, boolean open, long seen, List<Offer> offers) {}
    record Snapshot(long updated,List<Entry> entries,List<Home> homes,boolean shopsEnabled,int refreshSeconds,Item baseCurrency) {
        Snapshot(long updated,List<Entry> entries,List<Home> homes){this(updated,entries,homes,true,15,null);}
    }
    record Home(String map,int x,int y,int z,String label,int radius){}
    enum Kind { HOME }
    record SignRecord(String map,int x,int y,int z,String side,UUID owner,String player,String title,String token,Kind kind){
        SignRecord { Objects.requireNonNull(kind,"Missing or unknown Home type"); }
        Home home(int radius){
            return new Home(map,x,y,z,title.isBlank()?player+"'s Home":title+" ("+player+")",radius);
        }
    }
    final Map<String,SignRecord> signs=new LinkedHashMap<>();
    // The sign block is updated by Paper after SignChangeEvent. Reserve the position
    // until the next tick so two edits in one tick cannot claim overlapping areas.
    final Map<String,SignRecord> pendingHomes=new LinkedHashMap<>();
    Commissions commissions;
    static boolean covers(SignRecord h,String world,int x,int z,int radius){
        return h.map.equals(world)&&Math.hypot((double)x-h.x,(double)z-h.z)<=radius;
    }
    static SignRecord conflict(Collection<SignRecord> homes, String key, String world, int x, int z, int radius){
        for(var h:homes)if(covers(h,world,x,z,2*radius)&&!address(h.map,h.x,h.y,h.z).equals(key))return h;
        return null;
    }
    static void validateSpacing(Collection<SignRecord> records,int radius){
        var prior=new ArrayList<SignRecord>();
        for(var h:records){
            var other=conflict(prior,address(h.map,h.x,h.y,h.z),h.map,h.x,h.z,radius);
            if(other!=null)throw new IllegalArgumentException("Grouping radius "+radius+" overlaps Homes at "+
                address(h.map,h.x,h.y,h.z)+" and "+address(other.map,other.x,other.y,other.z));
            prior.add(h);
        }
    }
    Path signFile;
    NamespacedKey signKey;
    int radius,refreshSeconds,elapsed;
    boolean journeyMapEnabled;
    final WaypointSync homeSync=new WaypointSync();
    org.bukkit.plugin.Plugin journeyMap;
    JourneyMapAdapter waypointStore;
    WaypointVisibility visibility;
    long lastWaypointWarning;
    static String address(String map,int x,int y,int z){return map+":"+x+":"+y+":"+z;}
    void loadSigns(){
        signFile=cache.resolveSibling("homes.json");
        signKey=new NamespacedKey(settings.namespace(),"home_id");
        try{
            if(Files.exists(signFile))for(var s:gson.fromJson(Files.readString(signFile),SignRecord[].class)){
                org.bukkit.block.sign.Side.valueOf(s.side);
                if(s.map==null||s.map.isBlank()||s.owner==null||s.title==null||s.player==null||s.token==null||
                    s.token.isBlank()||signs.putIfAbsent(address(s.map,s.x,s.y,s.z),s)!=null)
                    throw new IllegalArgumentException("Invalid or duplicate Home record");
            }
        }catch(Exception ex){throw new IllegalStateException("Cannot read homes.json, refusing to overwrite",ex);}
        try{validateSpacing(signs.values(),radius);}
        catch(IllegalArgumentException overlap){
            var prior=cache.resolveSibling("grouping-radius.txt");
            if(!Files.isRegularFile(prior))throw overlap;
            try{
                var previous=Integer.parseInt(Files.readString(prior).strip());
                if(previous<1||previous>=radius)throw overlap;
                validateSpacing(signs.values(),previous);
                getLogger().warning(overlap.getMessage()+". Keeping previous grouping radius "+previous+". Correct config.yml.");
                configure(settings.withGrouping(previous));
            }catch(IOException ex){throw new IllegalStateException("Cannot read previous grouping radius",ex);}
        }
        rememberRadius();
        getLogger().info("Loaded "+signs.size()+" map signs, radius "+radius);
    }
    // Persist the candidate before changing the block token or publishing the Home.
    static boolean commitHome(Path file, Map<String,SignRecord> live, String key, SignRecord next,
                              java.util.function.BooleanSupplier applyToken) throws IOException {
        var proposed=new LinkedHashMap<>(live);
        proposed.put(key,next);
        var json=new Gson();
        atomic(file,json.toJson(proposed.values()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        boolean applied=false;
        try{
            applied=applyToken.getAsBoolean();
            if(applied)live.put(key,next);
            return applied;
        }finally{
            if(!applied)atomic(file,json.toJson(live.values()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
    boolean dirtyHomes;
    boolean saveSigns(){
        try{atomic(signFile,gson.toJson(signs.values()).getBytes(java.nio.charset.StandardCharsets.UTF_8));dirtyHomes=false;return true;}
        catch(IOException ex){dirtyHomes=true;getLogger().log(Level.SEVERE,"Cannot save map signs",ex);return false;}
    }
    static Kind tag(String text,String tag){
        return clean(text).equalsIgnoreCase(tag) ? Kind.HOME : null;
    }
    Kind markerKind(java.util.function.IntFunction<Component> lines){
        return tag(plain(lines.apply(0)),settings.tag());
    }
    static String title(Component line){return clean(plain(line)).replaceAll("[\\p{Cf}<>]","").strip();}
    static String signTitle(java.util.function.IntFunction<Component> line){
        var name=new StringJoiner(" ");
        int start=1;
        while(start<4&&plain(line.apply(start-1)).strip().isEmpty())start++;
        for(int i=start;i<=3;i++){
            String part=title(line.apply(i));
            if(!part.isEmpty())name.add(part);
        }
        return name.toString();
    }
    boolean matches(org.bukkit.block.Sign sign,SignRecord s){
        var face=sign.getSide(org.bukkit.block.sign.Side.valueOf(s.side));
        return s.token.equals(sign.getPersistentDataContainer().get(signKey,PersistentDataType.STRING))
            &&markerKind(face::line)==s.kind;
    }
    void reconcileSigns(){
        boolean changed=false;
        var it=signs.entrySet().iterator();
        while(it.hasNext()){
            var entry=it.next();
            var s=entry.getValue();
            var w=Bukkit.getWorld(s.map);
            if(s.kind!=Kind.HOME||!maps.containsKey(s.map)||w==null||!w.isChunkLoaded(s.x>>4,s.z>>4))continue;
            if(!(w.getBlockAt(s.x,s.y,s.z).getState() instanceof org.bukkit.block.Sign sign)||!matches(sign,s)){
                it.remove();
                changed=true;
                continue;
            }
            // Upgrade one-line labels without changing the registered owner or sign.
            String name=signTitle(sign.getSide(org.bukkit.block.sign.Side.valueOf(s.side))::line);
            if(!name.equals(s.title)){
                entry.setValue(new SignRecord(s.map,s.x,s.y,s.z,s.side,s.owner,s.player,name,s.token,s.kind));
                changed=true;
            }
        }
        if(changed||dirtyHomes)saveSigns();
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void guard(org.bukkit.event.block.SignChangeEvent e){
        if(!maps.containsKey(e.getBlock().getWorld().getName()))return;
        if(markerKind(e::line)!=null&&!e.getPlayer().hasPermission(Identity.ID+".home")){
            e.setCancelled(true);
            e.getPlayer().sendMessage("You don't have permission to register a public Home.");
            return;
        }
        var b=e.getBlock();
        var world=b.getWorld().getName();
        var key=address(world,b.getX(),b.getY(),b.getZ());
        if(markerKind(e::line)!=null){
            var other=conflict(signs.values(),key,world,b.getX(),b.getZ(),radius);
            if(other==null)other=conflict(pendingHomes.values(),key,world,b.getX(),b.getZ(),radius);
            if(other!=null){
                e.setCancelled(true);
                e.getPlayer().sendMessage("Home overlaps "+other.home(radius).label()+". Place the sign more than "+
                    (2*radius)+" blocks horizontally from its sign.");
                return;
            }
            if(pendingHomes.containsKey(key)){
                e.setCancelled(true);
                e.getPlayer().sendMessage("This Home is being registered. Please retry.");
                return;
            }
        }
        var s=signs.get(key);
        if(s==null||!(b.getState() instanceof org.bukkit.block.Sign sign)||!matches(sign,s))return;
        boolean same=s.side.equals(e.getSide().name());
        if(same?!s.owner.equals(e.getPlayer().getUniqueId()):markerKind(e::line)!=null){
            e.setCancelled(true);
            e.getPlayer().sendMessage("Only one map marker per sign. Only its creator can edit the marked side.");
        }
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void registerMarker(org.bukkit.event.block.SignChangeEvent e){
        var b=e.getBlock();
        var map=b.getWorld().getName();
        if(!maps.containsKey(map))return;
        var key=address(map,b.getX(),b.getY(),b.getZ());
        var side=e.getSide();
        var kind=markerKind(e::line);
        if(kind==null){
            if(signs.containsKey(key))Bukkit.getScheduler().runTask(this,this::reconcileSigns);
            return;
        }
        var player=e.getPlayer();
        if(!player.hasPermission(Identity.ID+".home"))return;
        var s=new SignRecord(map,b.getX(),b.getY(),b.getZ(),side.name(),player.getUniqueId(),player.getName(),signTitle(e::line),UUID.randomUUID().toString(),kind);
        pendingHomes.put(key,s);
        // Paper applies the edited text after the event. Only register a committed sign.
        Bukkit.getScheduler().runTask(this,()->{
            if(!pendingHomes.remove(key,s)||e.isCancelled()||conflict(signs.values(),key,map,s.x,s.z,radius)!=null)return;
            if(!b.getWorld().isChunkLoaded(s.x>>4,s.z>>4)||!(b.getState() instanceof org.bukkit.block.Sign sign))return;
            var face=sign.getSide(side);
            if(markerKind(face::line)!=kind||!s.title.equals(signTitle(face::line)))return;
            var existing=signs.get(key);
            boolean same=existing!=null && existing.owner.equals(s.owner) && existing.side.equals(s.side)
                && matches(sign,existing);
            if(!maps.containsKey(map)||!player.hasPermission(Identity.ID+".home"))return;
            if(existing!=null&&!same&&matches(sign,existing))return;
            var next=same?new SignRecord(map,s.x,s.y,s.z,s.side,s.owner,s.player,s.title,existing.token,kind):s;
            try{
                if(commitHome(signFile,signs,key,next,()->{
                    if(same)return true;
                    sign.getPersistentDataContainer().set(signKey,PersistentDataType.STRING,next.token);
                    return sign.update(false,false);
                })){
                    dirtyHomes=false;
                    if(commissions!=null)commissions.remember(player);
                    player.sendMessage(Component.text("Public BlueMap home: "+next.home(radius).label
                        +" ("+radius+" blocks). Break this sign to remove it."));
                    return;
                }
            }catch(IOException|RuntimeException ex){
                dirtyHomes=true;
                getLogger().log(Level.SEVERE,"Cannot commit Home. Retrying the last committed registry.",ex);
            }
            player.sendMessage("Home could not be saved. Please contact an admin and edit the sign again.");
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void broken(org.bukkit.event.block.BlockBreakEvent e){
        var b=e.getBlock();
        if(signs.containsKey(address(b.getWorld().getName(),b.getX(),b.getY(),b.getZ())))
            Bukkit.getScheduler().runTask(this,this::reconcileSigns);
    }
    final Gson gson = new Gson();
    final Map<String, Entry> entries = new TreeMap<>();
    final Map<String,String> maps=new LinkedHashMap<>();
    boolean shopsOnly,villagersOnly;
    Shops shops;
    BlueMapAPI api;
    Path root, cache;
    volatile boolean writing;
    private final Object publishLock=new Object();
    private boolean stopping;
    volatile long lastWarning;
    Settings settings;
    private volatile TradeSearch search;
    private final MerchantLocator locator = new MerchantLocator(this);
    Entry publishedMerchant(String key) {
        var current=search;
        return current==null || !entries.containsKey(key) ? null : current.entry(key);
    }
    volatile long publishedAt;
    volatile int publishedShops, publishedVillagers;
    volatile String iconStatus="waiting";

    private void rememberRadius(){
        try{
            atomic(cache.resolveSibling("grouping-radius.txt"),Integer.toString(radius).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        }catch(IOException ex){getLogger().log(Level.WARNING,"Cannot record last working radius",ex);}
    }
    void configure(Settings next){
        search=null;
        settings=next;
        locator.clear();
        shopsOnly=next.shopsOnly();
        villagersOnly=next.villagersOnly();
        radius=next.grouping();
        journeyMapEnabled=next.journey();
        refreshSeconds=next.refresh();
        maps.clear();
        maps.putAll(next.maps());
        Objects.requireNonNull(Bukkit.getPluginManager().getPermission(Identity.ID+".home"))
            .setDefault(next.homeDefault());
        Objects.requireNonNull(Bukkit.getPluginManager().getPermission(Identity.ID+".commission"))
            .setDefault(next.commissions().permission());
    }
    private Commissions prepareCommissions(Settings next){
        return next.commissions().enabled()&&commissions==null?new Commissions(this):commissions;
    }
    void applyCommissions(Commissions prepared){
        if(settings.commissions().enabled()){
            if(commissions==null){
                commissions=Objects.requireNonNull(prepared);
                commissions.start();
                Bukkit.getPluginManager().registerEvents(commissions,this);
            }
            Bukkit.getOnlinePlayers().forEach(commissions::remember);
        }else if(commissions!=null){
            commissions.stop();
            commissions=null;
        }
    }
    @Override public boolean onCommand(org.bukkit.command.CommandSender sender,
            org.bukkit.command.Command command,String label,String[] args){
        String action=args.length==0?"help":args[0].toLowerCase(Locale.ROOT);
        if(action.equals("commission")){
            if(commissions!=null)commissions.handle(sender,args);
            else sender.sendMessage("Commissions are disabled.");
            return true;
        }
        if(action.equals("reload")||action.equals("status")){
            if(!TradeChat.permitted(sender,action)){
                sender.sendMessage("You don't have permission to run this command.");
                return true;
            }
            if(args.length>1){
                if(!action.equals("reload")||args.length!=2||!args[1].equalsIgnoreCase("web")){
                    sender.sendMessage(action.equals("reload")?"/bmtrades reload [web]":"/bmtrades status");
                    return true;
                }
                if(api==null){sender.sendMessage("BlueMap is not ready.");return true;}
                try{
                    DirectoryAssets.update(this,root,getDataFolder().toPath().resolveSibling(getFile().getName()),getServer().getUpdateFolderFile().toPath());
                    sender.sendMessage("Web assets published. Refresh the browser. Leave the staged JAR for the next restart.");
                }catch(Exception ex){sender.sendMessage("Web update failed. "+ex.getMessage());}
                return true;
            }
            if(action.equals("status")){
                sender.sendMessage("BlueMap "+(api==null?"waiting":"connected")+" | Shopkeepers "+(shops!=null?"enabled":"unavailable")
                    +" | JourneyMap "+(!journeyMapEnabled?"disabled":waypointStore==null?"unavailable":"enabled"));
                sender.sendMessage("Published "+publishedShops+" shops and "+publishedVillagers+" villagers. Registered Homes "+signs.size()
                    +". Icons "+iconStatus+". Last publication "+(publishedAt==0?"pending":java.time.Instant.ofEpochMilli(publishedAt)));
                sender.sendMessage("Grouping radius "+radius+" | Commissions "+(commissions==null?"disabled":settings.commissions().shadow()?"simulation":settings.commissions().rate()+"%"));
                sender.sendMessage(settings.search(""));
                return true;
            }
            if(writing){sender.sendMessage("Publication in progress. Retry in a moment.");return true;}
            try{
                var next=readSettings();
                if(!settings.web().directory().equals(next.web().directory())||
                   !settings.layers().equals(next.layers())||
                   !settings.namespace().equals(next.namespace())||!settings.tag().equals(next.tag())){
                    sender.sendMessage("Directory, Home tag or namespace changes need a restart.");
                    return true;
                }
                if(!pendingHomes.isEmpty())throw new IllegalStateException("A Home is being registered. Retry in a moment.");
                validateSpacing(signs.values(),next.grouping());
                // Check private storage before publishing or changing any visibility settings.
                var prepared=prepareCommissions(next);
                if(commissions!=null)commissions.beforeReload();
                if(api!=null)DirectoryAssets.publishWeb(this,root,next);
                reloadConfig();
                configure(next);
                rememberRadius();
                applyCommissions(prepared);
                if(api!=null&&"unavailable".equals(iconStatus))DirectoryAssets.prepareIcons(this,root);
                elapsed=0;
                refresh();
                sender.sendMessage("Trade directory reloaded.");
            }catch(Exception ex){sender.sendMessage("Could not reload the trade directory. "+ex.getMessage());}
            return true;
        }
        var index=search;
        if(action.equals("locate")){
            if(sender instanceof org.bukkit.entity.Player player && player.hasPermission("tradedirectory.use"))
                locator.start(player,args);
            else sender.sendMessage("You can't use that command here.");
            return true;
        }
        if(action.equals("list")){
            TradeChat.homes(sender,args,settings,index,signs.values(),radius,commissions);
            return true;
        }
        TradeChat.execute(sender,action,args,settings,index,commissions!=null,
            lookup -> lookupTrades(sender,index,lookup,true));
        return true;
    }
    // Only the immutable lookup and index cross to the worker. Sender access and
    // the in-flight set stay on the server thread.
    private final Set<org.bukkit.command.CommandSender> searching=new HashSet<>();
    private void lookupTrades(org.bukkit.command.CommandSender sender,TradeSearch index,TradeChat.Lookup lookup,boolean retry){
        if(searching.size()>=16){
            sender.sendMessage("Trade search is busy. Try again shortly.");
            return;
        }
        if(!searching.add(sender)){
            sender.sendMessage("Your previous search is still running.");
            return;
        }
        var scheduler=Bukkit.getScheduler();
        java.util.concurrent.CompletableFuture.supplyAsync(
            () -> lookup.run(index),task -> scheduler.runTaskAsynchronously(this,task)
        ).whenCompleteAsync((hits,error)->{
            searching.remove(sender);
            if(sender instanceof org.bukkit.entity.Player player&&!player.isOnline())return;
            if(!sender.hasPermission("tradedirectory.use"))return;
            if(error!=null){
                getLogger().log(Level.WARNING,"Trade search failed",error);
                sender.sendMessage("Trade search failed.");
            }else if(search!=index){
                // A normal refresh can land between the query and the next tick.
                var latest=search;
                if(retry&&latest!=null)lookupTrades(sender,latest,lookup,false);
                else sender.sendMessage("The directory changed. Please search again.");
            }else{
                TradeChat.results(sender,settings,lookup,hits,sender instanceof org.bukkit.entity.Player p
                    ? locator.links(p) : hit -> Component.empty());
            }
        },task -> scheduler.runTask(this,task));
    }
    @Override public List<String> onTabComplete(org.bukkit.command.CommandSender sender,
            org.bukkit.command.Command cmd,String alias,String[] args){
        return TradeChat.complete(sender,args,search,commissions!=null);
    }
    private Settings readSettings(){
        try{
            var candidate=new org.bukkit.configuration.file.YamlConfiguration();
            candidate.load(new File(getDataFolder(),"config.yml"));
            candidate.setDefaults(Objects.requireNonNull(getConfig().getDefaults()));
            return Settings.read(candidate);
        }catch(IOException|org.bukkit.configuration.InvalidConfigurationException ex){
            throw new IllegalStateException("Cannot read config.yml",ex);
        }
    }
    public void onEnable() {
        cache=getDataFolder().toPath().resolve("last-seen.json");
        try {
            Files.createDirectories(cache.getParent());
            if(Files.exists(cache))entries.putAll(readEntries(Files.readString(cache)));
        } catch(Exception ex){ throw new IllegalStateException("Cannot read last-seen.json, refusing to overwrite",ex); }
        saveDefaultConfig();
        configure(readSettings());
        loadSigns();
        applyCommissions(prepareCommissions(settings));
        visibility=new WaypointVisibility(this);
        Bukkit.getPluginManager().registerEvents(locator,this);
        Bukkit.getScheduler().runTaskTimer(this,locator::tick,10,10);
        Bukkit.getPluginManager().registerEvents(visibility,this);
        Bukkit.getPluginManager().registerEvents(this,this);
        // Check for BlueMap readiness each second. Only run the scan on the configured interval.
        Bukkit.getScheduler().runTaskTimer(this,()->{
            if(api==null||++elapsed>=refreshSeconds){
                elapsed=0;
                refresh();
            }
        },1,20);
    }
    public void onDisable(){
        if(commissions!=null)commissions.stop();
        synchronized(publishLock){
            stopping=true;
            search=null;
            if(root!=null)try{clearFeed(root);}catch(IOException ex){warn(ex);}
        }
        if(dirtyHomes)saveSigns();
        if(api!=null) for(var m:api.getMaps()){
            m.getMarkerSets().remove(settings.layers().shops());
            m.getMarkerSets().remove(settings.layers().villagers());
            m.getMarkerSets().remove(settings.layers().homes());
            m.getMarkerSets().remove(settings.layers().borders());
        }
    }
    void warn(Exception ex){
        if(System.currentTimeMillis()-lastWarning>60000){
            getLogger().log(Level.WARNING,"Directory refresh problem",ex);
            lastWarning=System.currentTimeMillis();
        }
    }
    static void clearFeed(Path folder) throws IOException {
        atomic(folder.resolve("trades.json"),"{\"entries\":[],\"homes\":[],\"updated\":0}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    void install(BlueMapAPI next) throws IOException {
        var web=next.getWebApp();
        root=web.getWebRoot().resolve(settings.web().directory());
        Files.createDirectories(root);
        search=null;
        clearFeed(root);
        DirectoryAssets.install(this,root);
        if(api!=next)web.registerScript(settings.web().directory()+"/map.js?v="+
            Integer.toHexString(Arrays.hashCode(Files.readAllBytes(root.resolve("map.js")))));
        for(var map:next.getMaps())settings.layers().orderLayers(map.getMarkerSets(),settings.priorities());
        api=next;
        getLogger().info("Publishing trades.json in "+root+" for "+api.getMaps().stream().map(BlueMapMap::getId).toList());
    }
    static void atomic(Path path,byte[] data) throws IOException {
        var tmp=Files.createTempFile(path.getParent(),"publish-",".tmp");
        try{
            Files.write(tmp,data);
            try{Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ex){Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);}
        } finally {Files.deleteIfExists(tmp);}
    }
    static String plain(Component text){
        return text==null?"":PlainTextComponentSerializer.plainText().serialize(text);
    }
    static String clean(String value){
        return value==null?"":value.replaceAll("§.","").replaceAll("\\p{Cntrl}"," ").strip();
    }
    static String title(String key){
        var out=new StringJoiner(" ");
        for(var part:key.toLowerCase(Locale.ROOT).split("_"))
            if(!part.isEmpty())out.add(Character.toUpperCase(part.charAt(0))+part.substring(1));
        return out.toString();
    }
    static final NamespacedKey DURATION_BONUS=new NamespacedKey("auraskills","duration_bonus");
    static String duration(int ticks,int bonusTicks){
        if(ticks==-1)return "∞";
        long time=((long)ticks+Math.max(0,bonusTicks))/20;
        return String.format(Locale.ROOT,"%d:%02d",time/60,time%60);
    }
    static String effect(PotionEffect effect,int bonusTicks){
        return title(effect.getType().getKey().getKey())+" "+(effect.getAmplifier()+1)+" "+
            duration(effect.getDuration(),effect.getType().isInstant()?0:bonusTicks);
    }
    static boolean glint(Boolean override,boolean enchanted,boolean trackedCompass){
        return override!=null?override:enchanted||trackedCompass;
    }
    static Item item(ItemStack stack){
        var id=stack.getType().getKey().getKey();
        var meta=stack.getItemMeta();
        String name=title(id);
        var extra=new ArrayList<String>();
        if(meta!=null){
            String custom=clean(plain(meta.hasCustomName()?meta.customName():meta.itemName()));
            if(!custom.isEmpty()) name=custom;
            if(meta instanceof BookMeta b && b.hasTitle())name=plain(b.title());
            var enchants=meta instanceof EnchantmentStorageMeta book?book.getStoredEnchants():meta.getEnchants();
            enchants.forEach((k,v)->extra.add(title(k.getKey().getKey())+" "+v));
            if(meta instanceof PotionMeta p){
                // AuraSkills stores extra ticks separately from vanilla potion contents.
                var data=p.getPersistentDataContainer();
                int bonus=data.has(DURATION_BONUS,PersistentDataType.INTEGER)
                    ?data.getOrDefault(DURATION_BONUS,PersistentDataType.INTEGER,0):0;
                var base=p.getBasePotionType();
                if(base!=null){
                    if(base.getPotionEffects().isEmpty())extra.add(title(base.getKey().getKey()));
                    for(var e:base.getPotionEffects())extra.add(effect(e,bonus));
                }
                for(var e:p.getCustomEffects())extra.add(effect(e,bonus));
            }
        }
        // The carrier material still identifies the trade. A vanilla display model
        // may render a different item, including a tinted potion on a non-potion stack.
        var model=meta!=null&&meta.hasItemModel()?meta.getItemModel():null;
        var icon=model!=null&&model.getNamespace().equals("minecraft")&&!model.getKey().equals(id)
            ?model.getKey():null;
        var contents=stack.getData(io.papermc.paper.datacomponent.DataComponentTypes.POTION_CONTENTS);
        var color=contents==null?null:contents.customColor();
        // Read effective components, including defaults supplied by the vanilla item.
        Boolean override=stack.getData(io.papermc.paper.datacomponent.DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE);
        boolean tracked=stack.getType()==Material.COMPASS&&stack.hasData(io.papermc.paper.datacomponent.DataComponentTypes.LODESTONE_TRACKER);
        return new Item(id,stack.getAmount(),name,extra,0,icon,color==null?null:color.asRGB(),
            glint(override,meta!=null&&meta.hasEnchants(),tracked));
    }
    record Price(Item base,int baseLimit,Item high,int highLimit,int threshold){
        List<Item> split(int n){
            int blocks=high!=null&&n>threshold?Math.min(highLimit,n/high.value):0;
            int units=blocks==0?n:n-blocks*high.value;
            if(n<=0||units>baseLimit)return List.of();
            if(blocks==0)return List.of(base.amount(units));
            if(units==0)return List.of(high.amount(blocks));
            return List.of(base.amount(units),high.amount(blocks));
        }
    }
    static Map<String,Entry> readEntries(String json){
        var result=new TreeMap<String,Entry>();
        for(var entry:new Gson().fromJson(json,Snapshot.class).entries){
            if(entry.map==null||entry.kind==null||entry.key==null||entry.key.startsWith("v")!=entry.kind.equals("Villager")
                ||entry.name==null||entry.owner==null||entry.seen<0
                ||!entry.key.matches("[sv][a-zA-Z0-9_-]+")||result.putIfAbsent(entry.key,entry)!=null)
                throw new IllegalArgumentException("Invalid or duplicate cached merchant");
            for(var offer:entry.offers){
                if(offer.pay.isEmpty()||offer.pay.size()>2)throw new IllegalArgumentException("Invalid offer");
                for(var item:java.util.stream.Stream.concat(offer.pay.stream(),java.util.stream.Stream.of(offer.get)).toList())
                    if(item.id==null||item.name==null||item.info==null||item.count<=0)
                        throw new IllegalArgumentException("Invalid cached item");
            }
        }
        return result;
    }
    // Only the observed stock belongs to the old snapshot. Glint, currency metadata
    // and the order of the two input slots can change between versions.
    static boolean sameTrade(Offer a,Offer b){
        if(!a.get.stockKey().equals(b.get.stockKey())||a.pay.size()!=b.pay.size())return false;
        var inputs=new ArrayList<>(a.pay.stream().map(Item::stockKey).toList());
        return b.pay.stream().allMatch(i->inputs.remove(i.stockKey()));
    }
    static List<Offer> restoreStock(List<Offer> configured,Entry old){
        if(old==null||old.seen==0)return configured;
        var remaining=new ArrayList<>(old.offers);
        var result=new ArrayList<Offer>();
        for(var offer:configured){
            var match=remaining.stream().filter(r->sameTrade(r,offer)).findFirst();
            result.add(match.isEmpty()?offer:new Offer(offer.pay,offer.get,match.get().soldOut));
            match.ifPresent(remaining::remove);
        }
        return result;
    }
    static Set<String> activeWorlds(Map<String,String> configured,Collection<String> available){
        var active=new HashSet<String>();
        configured.forEach((world,id)->{if(available.contains(id))active.add(world);});
        return active;
    }
    static boolean publish(Entry e,List<Home> homes,boolean shopsOnly,boolean villagersOnly){
        if(!(e.kind.equals("Villager")?villagersOnly:shopsOnly))return true;
        return homes.stream().anyMatch(h->contains(h,e));
    }
    static boolean contains(Home h,Entry e){
        return h.map.equals(e.map)&&Math.hypot((double)e.x-h.x,(double)e.z-h.z)<=h.radius;
    }
    static String id(Villager v){return "v"+v.getUniqueId();}
    static boolean locked(int xp,int level){return xp>0||level>1;}
    void villager(Villager v,long now){
        String key=id(v),map=v.getWorld().getName();
        if(!maps.containsKey(map))return;
        if(v.isDead()||!v.isAdult()||!locked(v.getVillagerExperience(),v.getVillagerLevel())
            ||(shops!=null&&shops.isShopkeeper(v))){
            entries.remove(key);return;
        }
        var loc=v.getLocation();
        var offers=new ArrayList<Offer>();
        for(var r:v.getRecipes())offers.add(new Offer(r.getIngredients().stream().filter(i->!i.getType().isAir())
            .map(Directory::item).toList(),item(r.getResult()),r.getUses()>=r.getMaxUses()));
        if(offers.isEmpty()){entries.remove(key);return;}
        entries.put(key,new Entry(key,"Villager",title(v.getProfession().getKey().getKey()),clean(plain(v.customName())),
            map,loc.getBlockX(),loc.getBlockY(),loc.getBlockZ(),true,now,offers));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void death(EntityDeathEvent e){if(e.getEntity() instanceof Villager v)entries.remove(id(v));}
    @EventHandler
    public void unload(EntitiesUnloadEvent e){
        for(var entity:e.getEntities())if(entity instanceof Villager v && !v.isDead()){
            try{villager(v,System.currentTimeMillis());}catch(Exception|LinkageError ex){warn(new IllegalStateException("Cannot read villager",ex));}
        }
    }
    void refresh(){
        try{
            if(!journeyMapEnabled)syncHomes(List.of(),Set.of());
            var next=BlueMapAPI.getInstance().orElse(null);
            if(next==null){
                if(!writing){search=null;if(api!=null){clearFeed(root);api=null;}}
                return;
            }
            if(writing)return;
            if(api!=next)install(next);
            long now=System.currentTimeMillis();
            var keys=new HashSet<String>();
            if(!Bukkit.getPluginManager().isPluginEnabled("Shopkeepers"))shops=null;
            else try{
                if(shops==null)shops=new Shops(this);
                shops.collect(keys,now);
            }catch(Exception|LinkageError ex){
                warn(new IllegalStateException("Shopkeepers integration unavailable",ex));
                keys.clear();
                shops=null;
            }
            for(World w:Bukkit.getWorlds())if(maps.containsKey(w.getName()))
                for(var v:w.getEntitiesByClass(Villager.class)){
                    keys.add(id(v));
                    try{villager(v,now);}catch(Exception|LinkageError ex){warn(new IllegalStateException("Cannot read villager",ex));}
                }
            entries.values().removeIf(e->{
                if(keys.contains(e.key))return false;
                if(!e.kind.equals("Villager"))return true;
                if(!maps.containsKey(e.map))return false;
                var w=Bukkit.getWorld(e.map);
                return w!=null&&w.isChunkLoaded(e.x>>4,e.z>>4)&&w.getChunkAt(e.x>>4,e.z>>4).isEntitiesLoaded();
            });
            reconcileSigns();
            var active=activeWorlds(maps,next.getMaps().stream().map(BlueMapMap::getId).toList());
            active.removeIf(world->Bukkit.getWorld(world)==null);
            var homes=homes(signs.values(),radius).stream().filter(h->active.contains(h.map)).toList();
            var all=new Snapshot(now,List.copyOf(entries.values()),homes);
            var snap=new Snapshot(now,all.entries.stream().filter(e->active.contains(e.map)
                &&publish(e,homes,shopsOnly,villagersOnly)).toList(),homes);
            try{markers(snap);}catch(Exception ex){warn(ex);}
            Path target=root.resolve("trades.json");
            var feed=new Snapshot(now,snap.entries,snap.homes,shops!=null,refreshSeconds,shops==null?null:shops.baseCurrency);
            writing=true;
            Bukkit.getScheduler().runTaskAsynchronously(this,()->{
                try{
                    byte[] bytes=gson.toJson(feed).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    // A failed search index must not block visibility changes in trades.json.
                    TradeSearch index=null;
                    try{index=new TradeSearch(feed);}
                    catch(RuntimeException ex){warn(new IllegalStateException("Could not index published trades",ex));}
                    synchronized(publishLock){
                        if(stopping)return;
                        atomic(target,bytes);
                        search=index;
                    }
                    publishedVillagers=(int)feed.entries.stream().filter(e->e.kind.equals("Villager")).count();
                    publishedShops=feed.entries.size()-publishedVillagers;
                    publishedAt=now;
                    atomic(cache,gson.toJson(all).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }catch(Exception ex){warn(ex);}
                finally{writing=false;}
            });
        }catch(Exception ex){warn(ex);}
    }
    static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
    static void homeMarkers(Home h,MarkerSet homes,MarkerSet borders,String path){
        var key="home_"+h.x+"_"+h.y+"_"+h.z;
        var label=escape(h.label);
        var pin=new POIMarker(label,new Vector3d(h.x+0.5,h.y+1,h.z+0.5));
        pin.setIcon(path+"/home.svg",21,42);
        pin.setDetail("<strong>"+label+"</strong><br>"+h.radius+" block radius");
        homes.put(key,pin);
        borders.put(key,ShapeMarker.builder().label(label)
            .shape(de.bluecolored.bluemap.api.math.Shape.createCircle(h.x+0.5,h.z+0.5,h.radius,64),h.y)
            .centerPosition().depthTestEnabled(false).lineWidth(2)
            .lineColor(new de.bluecolored.bluemap.api.math.Color(89,229,168,0.8f))
            .fillColor(new de.bluecolored.bluemap.api.math.Color(89,229,168,0.1f)).build());
    }
    static List<Home> homes(Collection<SignRecord> records,int radius){
        return records.stream().filter(s->s.kind==Kind.HOME).map(s->s.home(radius)).toList();
    }
    static List<WaypointStore.Point> homePoints(Collection<Home> homes,Set<String> published,
                                              Map<String,String> dimensions){
        var points=new ArrayList<WaypointStore.Point>();
        for(var h:homes){
            if(!published.contains(h.map))continue;
            String dimension=dimensions.get(h.map);
            if(dimension==null)continue;
            points.add(new WaypointStore.Point("home:"+address(h.map,h.x,h.y,h.z),
                h.label,h.radius+" block radius",dimension,h.x,h.y,h.z));
        }
        return points;
    }
    // This runs on the server thread. A missing or incompatible companion must
    // never prevent the trade snapshot or BlueMap layers from being published.
    void syncHomes(Collection<Home> homes,Set<String> published){
        try{
            var plugin=Bukkit.getPluginManager().getPlugin("journeymap");
            if(plugin==null||!plugin.isEnabled()){
                journeyMap=null;
                waypointStore=null;
                return;
            }
            if(plugin!=journeyMap){
                waypointStore=new JourneyMapAdapter(plugin,settings.namespace());
                journeyMap=plugin;
            }
            var dimensions=new HashMap<String,String>();
            for(var id:published){
                var world=Bukkit.getWorld(id);
                if(world!=null)dimensions.put(id,world.key().asString());
            }
            homeSync.apply(waypointStore,homePoints(homes,published,dimensions),()->visibility.online(waypointStore));
        }catch(Exception|LinkageError ex){
            long now=System.currentTimeMillis();
            if(now-lastWaypointWarning>60000){
                getLogger().log(Level.WARNING,"JourneyMap Home sync failed. Will retry on the next refresh.",ex);
                lastWaypointWarning=now;
            }
        }
    }
    void markers(Snapshot snap){
        var published=new HashSet<String>();
        for(var map:api.getMaps()){
            if(!maps.containsValue(map.getId())){
                for(String id:settings.layers().priorities().keySet())map.getMarkerSets().remove(id);
                continue;
            }
            var players=new MarkerSet("Player shops");
            var villagers=new MarkerSet("Villager trades");
            villagers.setDefaultHidden(true);
            for(var e:snap.entries){
                if(!map.getId().equals(maps.get(e.map)))continue;
                boolean vill=e.kind.equals("Villager");
                String label=escape((e.owner.isBlank()?"":e.owner+" / ")+(e.name.isBlank()?e.kind:e.name));
                var pin=new POIMarker(label,new Vector3d(e.x+0.5,e.y+1,e.z+0.5));
                pin.setDetail("<strong>"+label+"</strong><br>"+(e.open?e.offers.size()+" trades":"Closed")
                    +"<br><a href=\""+settings.web().directory()+"/trades.html#"+e.key+"\" target=\"_blank\" rel=\"noopener\">View trades</a>");
                (vill?villagers:players).getMarkers().put(e.key,pin);
            }
            map.getMarkerSets().put(settings.layers().shops(),players);
            map.getMarkerSets().put(settings.layers().villagers(),villagers);
            var homes=new MarkerSet("Homes");
            var borders=new MarkerSet("Home areas");
            borders.setDefaultHidden(true);
            for(var h:snap.homes)if(map.getId().equals(maps.get(h.map)))homeMarkers(h,homes,borders,settings.web().directory());
            map.getMarkerSets().put(settings.layers().homes(),homes);
            map.getMarkerSets().put(settings.layers().borders(),borders);
            maps.forEach((world,id)->{if(id.equals(map.getId()))published.add(world);});
            settings.layers().orderLayers(map.getMarkerSets(),settings.priorities());
        }
        if(journeyMapEnabled)syncHomes(snap.homes,published);
    }
}
