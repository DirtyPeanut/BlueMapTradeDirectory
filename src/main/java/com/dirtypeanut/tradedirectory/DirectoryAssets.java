// Shared with DirtyPeanut/BlueMapSignMarkersExtended (MIT).
package com.dirtypeanut.tradedirectory;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.bukkit.Bukkit;
import java.util.zip.ZipFile;

/** Publish the directory independently of other add-ons and their web roots. */
final class DirectoryAssets {
    private final IconCache cache;
    private DirectoryAssets(IconCache cache){this.cache=cache;}
    static void validate(Path file) throws IOException {
        try(var zip=new ZipFile(file.toFile())){
            var entry=zip.getEntry("items.json");
            var atlas=zip.getEntry("atlas.png");
            if(entry==null||entry.getSize()>1000000||atlas==null||atlas.getSize()<=0||atlas.getSize()>8_000_000)throw new IOException("Invalid atlas");
            try(var reader=new InputStreamReader(zip.getInputStream(entry),java.nio.charset.StandardCharsets.UTF_8)){
                var ids=new com.google.gson.Gson().fromJson(reader,String[].class);
                if(ids==null||ids.length==0||ids.length>10000)throw new IOException("Invalid icon list");
                if(new HashSet<>(Arrays.asList(ids)).size()!=ids.length)throw new IOException("Duplicate icon IDs");
                for(String id:ids)if(id==null||!id.matches("[a-z0-9_]{1,100}")||zip.getEntry(id+".png")==null)
                    throw new IOException("Invalid icon");
            }
        }
    }
    private static final String[] FILES={"directory.css","directory.js","map.js","home.svg","trades.html"};
    private static WebBundle bundle=new WebBundle("web/",FILES);

    static void update(Directory plugin, Path root, Path installed, Path updates) throws IOException {
        var next=bundle.staged(installed,updates);
        publishWeb(plugin,root,plugin.settings,next);
        bundle=next;
    }

    static void publishWeb(Directory plugin, Path root, Settings options) throws IOException {
        publishWeb(plugin,root,options,bundle);
    }
    private static void publishWeb(Directory plugin, Path root, Settings options, WebBundle source) throws IOException {
        Map<String,byte[]> assets=new LinkedHashMap<>();
        for(String name:FILES){
            var web=options.web();
            var folder=plugin.getDataFolder().toPath();
            var text=source.text(name);
            text=switch(name){
                case "trades.html" -> WebSettings.versionAssets(web.html(text,"Trade directory"),assets,"directory");
                case "directory.css" -> web.css(text,folder);
                case "directory.js" -> "'use strict';\nconst directoryOptions="+new com.google.gson.Gson().toJson(Map.of(
                    "maps",options.maps(),"labels",options.labels(),"grouping",options.grouping(),"poll",options.poll()))+";\n"+text;
                case "map.js" -> {
                    var extension=folder.resolve("map-extra.js");
                    yield web.buttonScript(text,Identity.ROOT,"Trade directory")
                        +(Files.isRegularFile(extension)?"\n"+Files.readString(extension):"");
                }
                default -> text;
            };
            assets.put(name,text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        WebBundle.publish(root,assets);
    }

    static void install(Directory plugin, Path root) throws IOException {
        publishWeb(plugin,root,plugin.settings);
        prepareIcons(plugin,root);
    }
    static void prepareIcons(Directory plugin, Path root){
        var blue=Bukkit.getPluginManager().getPlugin("BlueMap");
        var assets=new DirectoryAssets(new IconCache(blue.getDataFolder().toPath(),Bukkit.getMinecraftVersion()));
        plugin.iconStatus="preparing";
        Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{
            try{assets.publish(root);plugin.iconStatus="ready";}
            catch(Exception ex){plugin.iconStatus="unavailable";plugin.getLogger().warning("Cannot publish item icons. Using text labels. "+ex);}
        });
    }
    void publish(Path root) throws IOException {
        var pack=cache.prepare();
        try(var zip=new ZipFile(pack.toFile());var client=new ZipFile(cache.client().toFile())){
            var layers=List.of("potion_overlay","potion","splash_potion","lingering_potion","tipped_arrow_base","tipped_arrow_head");
            for(String name:layers){
                var entry=client.getEntry("assets/minecraft/textures/item/"+name+".png");
                if(entry!=null)try(var in=client.getInputStream(entry)){
                    Directory.atomic(root.resolve("layer-"+name+".png"),in.readAllBytes());
                }
            }
            for(String name:List.of("atlas.png","items.json")){
                try(var in=zip.getInputStream(zip.getEntry(name))){
                    Directory.atomic(root.resolve(name),in.readAllBytes());
                }
            }
        }
    }
}
