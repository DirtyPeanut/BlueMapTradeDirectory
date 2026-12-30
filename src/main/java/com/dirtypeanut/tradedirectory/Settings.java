package com.dirtypeanut.tradedirectory;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.permissions.PermissionDefault;
import java.util.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

record Settings(WebSettings web, Map<String,String> maps, Map<String,String> labels,
                Map<String,Integer> priorities, int grouping, int refresh, int poll,
                boolean shopsOnly, boolean villagersOnly, boolean journey,
                PermissionDefault homeDefault, String namespace, MarkerLayers layers, String tag, CommissionPolicy commissions) {
    static Settings read(FileConfiguration config) {
        for(String section:List.of("require-home","journey-map","map-ids","map-labels","web","layer-order","commissions"))
            if(config.contains(section,true)&&!config.isConfigurationSection(section))
                throw new IllegalArgumentException(section+" must be a configuration section");
        flag(config,"journey-map.visible-by-default",false);
        var web=WebSettings.read(config,"tradedirectory","trades.html",Identity.NAME,"Trade directory");
        var maps=new LinkedHashMap<String,String>();
        var labels=new LinkedHashMap<String,String>();
        for(String world:config.getStringList("worlds")){
            String map=config.getString("map-ids."+world,world);
            if(world.isBlank()||map.isBlank()||maps.containsKey(world)||maps.containsValue(map))
                throw new IllegalArgumentException("Each world needs a distinct BlueMap ID");
            maps.put(world,map);
            var label=config.getString("map-labels."+world,"");
            if(!label.isBlank())labels.put(world,label);
        }
        if(maps.isEmpty())throw new IllegalArgumentException("Configure at least one world");
        var priorities=new HashMap<String,Integer>();
        var order=config.getConfigurationSection("layer-order");
        if(order!=null)for(String key:order.getKeys(false)){
            if(!order.isInt(key))throw new IllegalArgumentException("Invalid priority for "+key);
            priorities.put(key,order.getInt(key));
        }
        var permission=permission(config,"home-permission-default");
        var commissions=new CommissionPolicy(flag(config,"commissions.enabled",false),
            flag(config,"commissions.shadow",false),permission(config,"commissions.permission-default"),
            number(config,"commissions.rate",5,1,100),number(config,"commissions.daily-limit",64,0,1000000),
            number(config,"commissions.daily-customer-limit",16,0,1000000));
        String namespace=config.getString("storage-namespace",Identity.ID);
        if(!namespace.matches("[a-z0-9_.-]+"))throw new IllegalArgumentException("Invalid storage namespace");
        String tag=config.getString("home-tag","[Home]").strip();
        if(tag.isBlank())throw new IllegalArgumentException("Empty home tag");
        return new Settings(web,Map.copyOf(maps),Map.copyOf(labels),Map.copyOf(priorities),
            number(config,"grouping-radius",64,1,4096),
            number(config,"refresh-seconds",15,5,3600),number(config,"browser-refresh-seconds",15,5,3600),
            flag(config,"require-home.player-shops",false),flag(config,"require-home.villagers",true),
            flag(config,"journey-map.enabled",false),permission,namespace,
            new MarkerLayers(config.getString("marker-namespace",Identity.ID)),tag,commissions);
    }
    private static PermissionDefault permission(FileConfiguration config,String path){
        return switch(config.getString(path,"op")){
            case "true","everyone" -> PermissionDefault.TRUE;
            case "false","none" -> PermissionDefault.FALSE;
            case "op" -> PermissionDefault.OP;
            default -> throw new IllegalArgumentException(path+" must be op, everyone or none");
        };
    }
    private static boolean flag(FileConfiguration config,String path,boolean fallback){
        if(config.contains(path)&&!config.isBoolean(path))throw new IllegalArgumentException("Invalid boolean for "+path);
        return config.getBoolean(path,fallback);
    }
    private static int number(FileConfiguration config,String path,int fallback,int min,int max){
        int value=config.getInt(path,fallback);
        if((config.contains(path)&&!config.isInt(path))||value<min||value>max)
            throw new IllegalArgumentException(path+" must be between "+min+" and "+max);
        return value;
    }
    Settings withGrouping(int value){
        return new Settings(web,maps,labels,priorities,value,refresh,poll,shopsOnly,villagersOnly,journey,
            homeDefault,namespace,layers,tag,commissions);
    }
    String search(String query){
        String page=web.page("trades.html");
        return query.isBlank()?page:page+"?q="+URLEncoder.encode(query,StandardCharsets.UTF_8);
    }
}
