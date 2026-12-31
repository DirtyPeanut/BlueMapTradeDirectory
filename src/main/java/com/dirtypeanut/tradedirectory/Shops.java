package com.dirtypeanut.tradedirectory;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import static com.dirtypeanut.tradedirectory.Directory.*;
import com.nisovin.shopkeepers.currency.Currencies;
import com.nisovin.shopkeepers.config.Settings;
import com.nisovin.shopkeepers.api.ShopkeepersAPI;
import com.nisovin.shopkeepers.api.shopkeeper.player.*;
import com.nisovin.shopkeepers.api.shopkeeper.player.buy.*;
import com.nisovin.shopkeepers.api.shopkeeper.player.book.*;
import com.nisovin.shopkeepers.api.shopkeeper.player.sell.*;
import com.nisovin.shopkeepers.api.shopkeeper.player.trade.*;

/** Keep optional Shopkeepers linkage outside the Paper listener. */
final class Shops {
    private final Directory directory;
    Item baseCurrency;
    Shops(Directory directory){this.directory=directory;}
    boolean isShopkeeper(Villager v){return ShopkeepersAPI.getShopkeeperRegistry().isShopkeeper(v);}
    Location visible(org.bukkit.entity.Player player,UUID id,Entry entry) {
        var shop=ShopkeepersAPI.getShopkeeperRegistry().getShopkeeperByUniqueId(id);
        if (!(shop instanceof PlayerShopkeeper ownerShop) || !shop.isValid() || shop.isVirtual() || ownerShop.isForHire()
            || !entry.map().equals(shop.getWorldName()) || entry.x()!=shop.getX() || entry.y()!=shop.getY()
            || entry.z()!=shop.getZ() || !shop.getShopObject().isActive()) return null;
        var object=shop.getShopObject();
        if (object instanceof com.nisovin.shopkeepers.api.shopobjects.entity.EntityShopObject entity)
            return MerchantLocator.visible(player,entity.getEntity());
        if (!(object instanceof com.nisovin.shopkeepers.api.shopobjects.block.BlockShopObject block)) return null;
        var sign=block.getBlock();
        if (sign==null) return null;
        var point=sign.getLocation().add(.5,.5,.5);
        return MerchantLocator.nearby(player,point) && player.hasLineOfSight(point) ? point.add(0,.8,0) : null;
    }

    void collect(Set<String> keys,long now){
        var pricing=price();
        baseCurrency=pricing.base();
        for(var s:ShopkeepersAPI.getShopkeeperRegistry().getAllPlayerShopkeepers()){
            String key="s"+s.getUniqueId();
            try{shop(s,key,now,pricing);keys.add(key);}
            catch(Exception|LinkageError ex){directory.warn(new IllegalStateException(key,ex));}
        }
    }
    static Item shopItem(ItemStack stack){
        var currency=Currencies.match(stack);
        var result=item(stack);
        return currency==null?result:result.currency(currency.getValue());
    }
    static Price price(){
        var base=Currencies.getBase();
        var high=Currencies.getHighOrNull();
        return new Price(item(base.getItemData().createItemStack(1)).currency(1),base.getMaxStackSize(),
            high==null?null:item(high.getItemData().createItemStack(1)).currency(high.getValue()),
            high==null?0:high.getMaxStackSize(),Settings.highCurrencyMinCost);
    }
    static List<Offer> unloaded(PlayerShopkeeper s,Price price){
        var offers=new ArrayList<Offer>();
        if(s instanceof BuyingPlayerShopkeeper b)
            for(var o:b.getOffers())offers.add(new Offer(List.of(shopItem(o.getItem().copy())),price.base().amount(o.getPrice()),null));
        if(s instanceof SellingPlayerShopkeeper sell)
            for(var o:sell.getOffers())offers.add(new Offer(price.split(o.getPrice()),shopItem(o.getItem().copy()),null));
        if(s instanceof BookPlayerShopkeeper book)
            for(var o:book.getOffers())offers.add(new Offer(price.split(o.getPrice()),new Item("written_book",1,clean(o.getBookTitle()),List.of()),null));
        if(s instanceof TradingPlayerShopkeeper t)
            for(var o:t.getOffers()){
                var pay=new ArrayList<Item>();
                pay.add(shopItem(o.getItem1().copy()));
                if(o.getItem2()!=null)pay.add(shopItem(o.getItem2().copy()));
                offers.add(new Offer(pay,shopItem(o.getResultItem().copy()),null));
            }
        offers.removeIf(o->o.pay().isEmpty());
        return offers;
    }
    void shop(PlayerShopkeeper s,String key,long now,Price pricing){
        String map=s.getWorldName();
        if(!s.isValid()||s.isVirtual()||s.isForHire()||!directory.maps.containsKey(map)){directory.entries.remove(key);return;}
        String kind=s instanceof BuyingPlayerShopkeeper?"Buying":s instanceof SellingPlayerShopkeeper?"Selling":
            s instanceof TradingPlayerShopkeeper?"Trading":"Books";
        boolean loaded=!s.getContainers().isEmpty()&&s.getContainers().stream().allMatch(c->{
            World w=Bukkit.getWorld(c.getWorldName());
            return w!=null&&w.isChunkLoaded(c.getX()>>4,c.getZ()>>4);
        });
        var old=directory.entries.get(key);
        List<Offer> offers=new ArrayList<>();
        if(loaded){
            for(var r:s.getTradingRecipes(null)){
                var pay=new ArrayList<Item>();
                pay.add(shopItem(r.getItem1().copy()));
                if(r.hasItem2())pay.add(shopItem(r.getItem2().copy()));
                offers.add(new Offer(pay,shopItem(r.getResultItem().copy()),r.isOutOfStock()));
            }
        } else {
            offers=restoreStock(unloaded(s,pricing),old);
        }
        directory.entries.put(key,new Entry(key,kind,clean(s.getName()),clean(s.getOwnerName()),map,
            s.getX(),s.getY(),s.getZ(),s.isOpen(),loaded?now:old==null?0:old.seen(),offers));
    }
}
