package com.dirtypeanut.tradedirectory;

import de.bluecolored.bluemap.api.markers.MarkerSet;
import java.util.HashMap;
import java.util.Map;

record MarkerLayers(String namespace) {
    MarkerLayers {
        if(!namespace.matches("[a-z0-9][a-z0-9_-]{0,63}"))
            throw new IllegalArgumentException("Invalid marker namespace");
    }
    String homes(){return namespace+"-homes";}
    String borders(){return namespace+"-home-areas";}
    String shops(){return namespace+"-shops";}
    String villagers(){return namespace+"-villagers";}
    Map<String,Integer> priorities(){
        return Map.of(homes(),20,borders(),21,shops(),30,villagers(),31);
    }
    void orderLayers(Map<String,MarkerSet> layers,Map<String,Integer> overrides){
        var order=new HashMap<>(priorities());
        order.putAll(overrides);
        order.forEach((id,priority)->{
            var layer=layers.get(id);
            if(layer!=null&&layer.getSorting()!=priority)layer.setSorting(priority);
        });
    }
}
