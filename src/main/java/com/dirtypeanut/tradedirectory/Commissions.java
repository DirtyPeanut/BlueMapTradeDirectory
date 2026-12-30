package com.dirtypeanut.tradedirectory;

import java.io.IOException;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.format.NamedTextColor.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.block.Sign;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import io.papermc.paper.event.player.PlayerTradeEvent;
import static com.dirtypeanut.tradedirectory.CommissionLedger.*;

/** A trade event alone never earns money. Paper increases the actual offer's use
 * counter after taking payment. Observe that transition before recording a sale. */
final class Commissions implements Listener {
    private static final String EARN="tradedirectory.commission", ADMIN=EARN+".admin";
    private static final List<String> COMMANDS=List.of("balance","collect","earnings","history","commission");
    private final Directory plugin;
    private final NamespacedKey receipt;
    private final Path folder;
    private final CommissionLedger real,shadow;
    private final Map<UUID,Sale> pending=new HashMap<>();
    private final CommissionQueue payments,simulations;
    private org.bukkit.scheduler.BukkitTask retries;
    private record Pages(boolean preview,List<Transaction> sales) {}
    private final Map<UUID,Pages> pages=new HashMap<>();
    private boolean scheduled;
    private record Sale(PlayerTradeEvent event, MerchantRecipe offer, int before, Purchase purchase,
                        Directory.SignRecord home, CommissionPolicy policy) {}
    Commissions(Directory plugin){
        this.plugin=plugin;
        receipt=new NamespacedKey(plugin,"commission_receipt");
        folder=plugin.getDataFolder().toPath().resolve("commissions");
        real=new CommissionLedger(folder.resolve("accounts"));
        shadow=new CommissionLedger(folder.resolve("shadow"));
        payments=new CommissionQueue(folder.resolve("retry/accounts"),real,this::error);
        simulations=new CommissionQueue(folder.resolve("retry/shadow"),shadow,this::error);
    }
    void start(){
        retries=Bukkit.getScheduler().runTaskTimer(plugin,this::retry,1L,200L);
        for(Player player:Bukkit.getOnlinePlayers())recover(player);
    }
    private CommissionPolicy policy(){return plugin.settings.commissions();}
    private void error(String action,Exception ex){
        plugin.getLogger().log(Level.SEVERE,"Commission "+action+" failed",ex);
    }
    // Bukkit cannot resolve offline permissions. Remember each owner's last
    // observed decision, scoped to the configured default and operator state.
    private Path permissionFile(UUID id){return folder.resolve("permissions").resolve(id+".txt");}
    void remember(Player p){
        var id=p.getUniqueId();
        if(plugin.signs.values().stream().noneMatch(h->h.owner().equals(id)))return;
        try{
            var path=permissionFile(id);
            Files.createDirectories(path.getParent());
            String value=policy().permission().name()+":"+p.isOp()+":"+p.hasPermission(EARN);
            Directory.atomic(path,value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }catch(IOException ex){error("permission save",ex);}
    }
    private boolean eligible(UUID id){
        Player online=Bukkit.getPlayer(id);
        if(online!=null)return online.hasPermission(EARN);
        var path=permissionFile(id);
        try{
            boolean op=Bukkit.getOfflinePlayer(id).isOp();
            if(Files.notExists(path))return policy().permission().getValue(op);
            return Files.readString(path).equals(policy().permission().name()+":"+op+":true");
        }catch(IOException ex){error("permission check",ex);return false;}
    }
    @EventHandler public void join(PlayerJoinEvent e){
        recover(e.getPlayer());
        remember(e.getPlayer());
    }
    @EventHandler public void quit(PlayerQuitEvent e){pages.remove(e.getPlayer().getUniqueId());remember(e.getPlayer());}
    private Directory.SignRecord home(Location location){
        var world=location.getWorld();
        if(world==null||!plugin.maps.containsKey(world.getName()))return null;
        Directory.SignRecord found=null;
        for(var h:plugin.signs.values()){
            if(!Directory.covers(h,world.getName(),location.getBlockX(),location.getBlockZ(),plugin.radius))continue;
            if(found!=null)return null;
            if(world.isChunkLoaded(h.x()>>4,h.z()>>4)
                &&(!(world.getBlockAt(h.x(),h.y(),h.z()).getState() instanceof Sign sign)||!plugin.matches(sign,h)))return null;
            found=h;
        }
        return found;
    }
    static int spent(MerchantRecipe offer){
        if(offer.getResult().getType()==Material.EMERALD)return 0;
        var first=offer.getAdjustedIngredient1();
        var inputs=offer.getIngredients();
        int count=emeralds(first);
        return count+(inputs.size()>1?emeralds(inputs.get(1)):0);
    }
    private static int emeralds(ItemStack item){
        return item!=null&&item.getType()==Material.EMERALD?item.getAmount():0;
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void trade(PlayerTradeEvent event){
        var buyer=event.getPlayer();
        UUID id=buyer.getUniqueId();
        finish(id); // resolve the preceding take before another shift-click iteration
        if(!(event.getMerchant() instanceof Villager v)||!event.willIncreaseTradeUses()
            ||(buyer.getGameMode()!=GameMode.SURVIVAL&&buyer.getGameMode()!=GameMode.ADVENTURE))return;
        if(Bukkit.getPluginManager().isPluginEnabled("Shopkeepers")){
            try{if(plugin.shops==null||plugin.shops.isShopkeeper(v))return;}
            catch(RuntimeException|LinkageError ex){
                plugin.warn(new IllegalStateException("Cannot distinguish shopkeepers from villagers. Skipping commission.",ex));
                return;
            }
        }
        var offer=event.getTrade();
        int price=spent(offer);
        if(price<=0)return;
        var h=home(v.getLocation());
        if(h==null||h.owner().equals(id)||!eligible(h.owner()))return;
        var result=Directory.item(offer.getResult());
        String item=Directory.clean(result.name()+(result.info().isEmpty()?"":" ("+String.join(", ",result.info())+")"));
        var purchase=new Purchase(System.currentTimeMillis(),buyer.getName(),result.id(),item,result.count(),price,h.home(plugin.radius).label());
        pending.put(id,new Sale(event,offer,offer.getUses(),purchase,h,policy()));
        if(!scheduled){
            scheduled=true;
            Bukkit.getScheduler().runTask(plugin,this::flush);
        }
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void statistic(PlayerStatisticIncrementEvent e){
        if(e.getStatistic()==Statistic.TRADED_WITH_VILLAGER)finish(e.getPlayer().getUniqueId());
    }
    private void finish(UUID buyer){
        var s=pending.remove(buyer);
        if(s==null||s.event.isCancelled()||!s.event.willIncreaseTradeUses()
            ||s.event.getTrade()!=s.offer||s.offer.getUses()!=s.before+1)return;
        var queue=s.policy.shadow()?simulations:payments;
        queue.add(s.home.owner(),new Credit(buyer,s.home.token(),s.purchase,s.policy));
    }
    void flush(){
        scheduled=false;
        for(var buyer:List.copyOf(pending.keySet()))finish(buyer);
        payments.flush();
        simulations.flush();
    }
    private void retry(){
        payments.retry();
        simulations.retry();
    }
    void beforeReload(){
        flush();
        if(payments.unsaved()||simulations.unsaved())throw new IllegalStateException("Commission storage unavailable");
        pages.clear();
    }
    void stop(){
        HandlerList.unregisterAll(this);
        if(retries!=null)retries.cancel();
        flush();
        retry();
        if(payments.unsaved()||simulations.unsaved())plugin.getLogger().severe("Commission storage unavailable. Unwritten credits at shutdown.");
        Bukkit.getOnlinePlayers().forEach(this::remember);
    }
    private void recover(Player player){
        var id=player.getUniqueId();
        try{
            var account=real.read(id);
            if(account.pending()!=null){
                var saved=player.getPersistentDataContainer().get(receipt,PersistentDataType.STRING);
                real.save(id,account.settle(saved));
                plugin.getLogger().info("Reconciled commission withdrawal "+account.pending().id()+" for "+id);
            }
        }catch(Exception ex){error("recovery for "+id,ex);}
    }
    private void collect(Player player, Account account) throws IOException {
        if(account.pending()!=null){player.sendMessage("Reconnect to reconcile your pending withdrawal.");return;}
        if(account.balance()<100){player.sendMessage("At least one whole emerald is required.");return;}
        var inv=player.getInventory();
        var contents=inv.getStorageContents();
        var emerald=new ItemStack(Material.EMERALD);
        int limit=Math.min(emerald.getMaxStackSize(),inv.getMaxStackSize());
        int capacity=0;
        for(var stack:contents){
            if(stack==null||stack.getType().isAir())capacity+=limit;
            else if(stack.isSimilar(emerald))capacity+=Math.max(0,limit-stack.getAmount());
        }
        var reserved=account.reserve(capacity);
        if(reserved==account){player.sendMessage("Make space in your inventory first.");return;}
        var claim=reserved.pending();
        int left=claim.count();
        for(int pass=0;pass<2;pass++)for(int i=0;i<contents.length&&left>0;i++){
            var stack=contents[i];
            boolean empty=stack==null||stack.getType().isAir();
            if((pass==1)!=empty||!empty&&!stack.isSimilar(emerald))continue;
            int prior=empty?0:stack.getAmount();
            int add=Math.min(left,Math.max(0,limit-prior));
            if(add>0){contents[i]=new ItemStack(Material.EMERALD,prior+add);left-=add;}
        }
        if(left!=0)throw new IllegalStateException("Inventory changed");
        var id=player.getUniqueId();
        // Reserve first. The receipt and the items persist together in player data.
        // A crash before the player save refunds the reservation on next login.
        real.save(id,reserved);
        var original=inv.getStorageContents();
        var token=claim.id().toString();
        var data=player.getPersistentDataContainer();
        var previous=data.get(receipt,PersistentDataType.STRING);
        boolean verified=false;
        try{
            inv.setStorageContents(contents);
            data.set(receipt,PersistentDataType.STRING,token);
            player.saveData();
            var file=Bukkit.getServer().getLevelDirectory().resolve("players/data").resolve(id+".dat");
            verified=savedReceipt(file,receipt.toString(),token);
        }finally{
            // If verification itself threw, leave the reservation pending. A
            // reconnect reconciles the receipt actually loaded with inventory.
            if(!verified){
                inv.setStorageContents(original);
                if(previous==null)data.remove(receipt);
                else data.set(receipt,PersistentDataType.STRING,previous);
            }
        }
        if(!verified){
            real.save(id,reserved.settle(null));
            player.sendMessage("Could not save your inventory. Your commission is still available.");
            return;
        }
        real.save(id,reserved.settle(token));
        player.sendMessage("Collected "+claim.count()+" emerald(s). Balance: "+display(reserved.balance()));
    }
    // Paper 26.3 and 26.4.1 save the inventory and BukkitValues together. saveData()
    // reports neither skipped writes nor IO errors. Look for this withdrawal's
    // fresh random TAG_String and verify the gzip checksum before committing.
    static boolean savedReceipt(Path file,String key,String token)throws IOException{
        if(Files.notExists(file))return false;
        var marker=new java.io.ByteArrayOutputStream();
        try(var out=new java.io.DataOutputStream(marker)){
            out.writeByte(8);
            out.writeUTF(key);
            out.writeUTF(token);
        }
        byte[] wanted=marker.toByteArray();
        try(var in=new java.util.zip.GZIPInputStream(Files.newInputStream(file))){
            byte[] buffer=new byte[8192+wanted.length];
            int carry=0;
            boolean found=false;
            for(int n;(n=in.read(buffer,carry,8192))!=-1;){
                int end=carry+n;
                for(int i=0;!found && i<=end-wanted.length;i++){
                    if(buffer[i]==8 && Arrays.equals(buffer,i,i+wanted.length,wanted,0,wanted.length))found=true;
                }
                carry=Math.min(end,wanted.length-1);
                System.arraycopy(buffer,end-carry,buffer,0,carry);
            }
            return found;
        }
    }
    static boolean command(String[] args){
        return args.length>0&&(args[0].equalsIgnoreCase("commission")||args[0].equalsIgnoreCase("history")||args.length==1&&COMMANDS.contains(args[0].toLowerCase(Locale.ROOT)));
    }
    static List<String> suggestions(CommandSender sender,String text){
        if(!sender.hasPermission("tradedirectory.use"))return List.of();
        return COMMANDS.stream().filter(c->c.startsWith(text.toLowerCase(Locale.ROOT))).toList();
    }
    void handle(CommandSender sender,String[] args){
        if(!sender.hasPermission("tradedirectory.use")&&!sender.hasPermission(ADMIN)){
            sender.sendMessage("You don't have permission to run this command.");return;
        }
        try{
            if(args[0].equalsIgnoreCase("history")){
                if(!(sender instanceof Player player)){sender.sendMessage("Use this command in game.");return;}
                if(args.length>2||args.length==2&&!args[1].matches("[1-9][0-9]?")){
                    sender.sendMessage("/bmtrades history [page]");return;
                }
                boolean preview=policy().shadow();
                history(player,preview,args.length==2?Integer.parseInt(args[1]):1);
                return;
            }
            if(args.length>1){
                if(!sender.hasPermission(ADMIN)){sender.sendMessage("Commission admin permission required.");return;}
                if(args.length==3&&args[1].equalsIgnoreCase("audit")){
                    UUID owner=UUID.fromString(args[2]);
                    report(sender,real.read(owner),false);
                    report(sender,shadow.read(owner),true);
                    return;
                }
                if(args.length==2&&args[1].equalsIgnoreCase("revoke")&&sender instanceof Player admin){
                    var block=admin.getTargetBlockExact(6);
                    if(block==null){sender.sendMessage("Look at the Home sign.");return;}
                    var key=Directory.address(block.getWorld().getName(),block.getX(),block.getY(),block.getZ());
                    var h=plugin.signs.remove(key);
                    if(h==null){sender.sendMessage("No registered Home at that block.");return;}
                    if(!plugin.saveSigns()){plugin.signs.put(key,h);throw new IOException("Cannot save Home registry");}
                    sender.sendMessage("Revoked "+h.home(plugin.radius).label()+". Existing earnings are unchanged.");
                    plugin.getLogger().info(sender.getName()+" revoked Home "+key);
                    return;
                }
                sender.sendMessage("/bmtrades commission audit <owner-uuid> or /bmtrades commission revoke");
                return;
            }
            if(!(sender instanceof Player player)){sender.sendMessage("Use this command in game.");return;}
            boolean preview=policy().shadow();
            if(args[0].equalsIgnoreCase("commission")){
                var h=home(player.getLocation());
                if(h==null){sender.sendMessage("No registered Home here.");return;}
                sender.sendMessage(h.home(plugin.radius).label()+": "+(!eligible(h.owner())?"ineligible":
                    (preview?"simulation only, ":"")+policy().rate()+"% on other players' emerald purchases."));
                return;
            }
            var account=(preview?shadow:real).read(player.getUniqueId());
            switch(args[0].toLowerCase(Locale.ROOT)){
                case "collect" -> {
                    if(preview)sender.sendMessage("Simulation only. No emeralds can be collected.");
                    else collect(player,account);
                }
                case "earnings" -> report(sender,account,preview);
                case "balance" -> sender.sendMessage((preview?"Simulated earnings: ":"Commission balance: ")+display(account.balance())+" emeralds");
            }
        }catch(Exception ex){
            error("command",ex);
            sender.sendMessage("Commission command failed. Check the server log before retrying.");
        }
    }
    private static final java.time.format.DateTimeFormatter TIME=java.time.format.DateTimeFormatter
            .ofPattern("MM/dd HH:mm",Locale.ENGLISH).withZone(ZoneOffset.UTC);
    private static String price(long amount){
        return amount%100==0?Long.toString(amount/100):display(amount);
    }
    private void history(Player player,boolean preview,int page)throws IOException{
        UUID owner=player.getUniqueId();
        var snapshot=pages.get(owner);
        if(page==1||snapshot==null||snapshot.preview()!=preview){
            snapshot=new Pages(preview,(preview?shadow:real).read(owner).history());
            pages.put(owner,snapshot);
        }
        var sales=snapshot.sales();
        if(sales.isEmpty()){player.sendMessage(text("No villager purchases recorded yet.",GRAY));return;}
        int count=Math.ceilDiv(sales.size(),5);
        if(page>count){player.sendMessage("Choose a page from 1 to "+count+".");return;}
        player.sendMessage(text((preview?"Simulated sales ":"Sales ")+page+"/"+count,GOLD)
            .append(text("  UTC  •  Paid / Earned (emeralds)",GRAY)));
        for(int i=(page-1)*5;i<Math.min(page*5,sales.size());i++){
            var row=sales.get(i);
            var sale=row.sale();
            long quantity=(long)row.trades()*sale.quantity();
            String item=(quantity>1?quantity+"× ":"")+sale.item();
            String detail=sale.home()+"\n"+item+"\n"+row.trades()+" × "+sale.spent()+" emeralds";
            player.sendMessage(text(TIME.format(Instant.ofEpochMilli(sale.at())),GRAY)
                .append(text("  "+sale.customer(),AQUA))
                .append(text("  "+item,WHITE))
                .append(text("  "+(long)row.trades()*sale.spent(),YELLOW))
                .append(text(" / ",DARK_GRAY))
                .append(text("+"+price(row.commission()),GREEN))
                .hoverEvent(text(detail)));
        }
        if(page<count)player.sendMessage(text("Older →",GOLD)
            .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/bmtrades history "+(page+1))));
    }
    private static void report(CommandSender sender,Account account,boolean preview){
        sender.sendMessage(preview?"Simulated commissions by Home":"Lifetime commissions by Home");
        for(var income:new TreeMap<>(account.homes()).values())sender.sendMessage(income.label()+": "+display(income.total()));
        sender.sendMessage((preview?"Simulated total: ":"Balance: ")+display(account.balance())+" emeralds");
    }
}
