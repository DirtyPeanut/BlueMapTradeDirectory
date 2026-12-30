package com.dirtypeanut.tradedirectory;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WebSettingsTest {
    @Test void sharedDefaults() throws Exception {
        try(var in=getClass().getResourceAsStream("/config.yml")){
            var config=YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8));
            assertFalse(config.getBoolean("journey-map.enabled",true));
            assertFalse(config.getBoolean("journey-map.visible-by-default",true));
            assertTrue(WebSettings.read(config,"catalog","index.html","Default","Items").showButton());
            config.set("web.show-button",false);
            var web=WebSettings.read(config,"catalog","index.html","Default","Items");
            assertFalse(web.showButton());
            assertTrue(web.buttonScript("/* button visibility */","catalog","Items").contains("return;"));
            config.set("web.show-button","invalid");
            assertThrows(IllegalArgumentException.class,()->WebSettings.read(config,"catalog","index.html","Default","Items"));
        }
    }
    @Test void branding(){
        var c=new YamlConfiguration();
        c.set("web.directory","custom");
        c.set("web.public-url","https://example.org/sub/");
        c.set("web.site-name","A & <B>");
        c.set("web.page-title","Market");
        c.set("web.guide-url","https://example.org/guide");
        c.set("web.button-label","Find \"items\"");
        var web=WebSettings.read(c,"catalog","index.html","Default","Items");
        assertEquals("https://example.org/sub/custom/index.html",web.url());
        String html=web.html("<title>old</title><header><div><b>old</b></div></header><h1>Items</h1><!-- server-guide -->","Items");
        assertTrue(html.contains("A &amp; &lt;B&gt;"));
        assertTrue(html.contains("https://example.org/guide"));
        assertFalse(html.contains("<B>"));
        assertEquals("const title=\"Find \\\"items\\\"\";",web.buttonScript("const title='Items';","catalog","Items"));
        c.set("web.directory","../oops");
        assertThrows(IllegalArgumentException.class,()->WebSettings.read(c,"catalog","index.html","Default","Items"));
        c.set("web.directory","catalog");
        c.set("web.logo-url","javascript:alert(1)");
        assertThrows(IllegalArgumentException.class,()->WebSettings.read(c,"catalog","index.html","Default","Items"));
    }
}
