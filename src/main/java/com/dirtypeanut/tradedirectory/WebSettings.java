package com.dirtypeanut.tradedirectory;

import org.bukkit.configuration.ConfigurationSection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.regex.Matcher;

/** Same web configuration contract in both independent BlueMap add-ons. */
public record WebSettings(String directory, String url, String site, String title, String button,
                          String logo, String guide, String guideLabel, String accent, String link, boolean showButton) {
    private static String text(ConfigurationSection config,String key,String fallback) {
        String value=config.getString("web."+key,"").strip();
        return value.isEmpty()?fallback:value;
    }
    private static String url(String value) {
        if(value.isEmpty())return "";
        try {
            var uri=URI.create(value);
            if(uri.getHost()!=null&&uri.getUserInfo()==null&&
               ("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme())))
                return uri.toASCIIString();
        } catch(IllegalArgumentException ignored) {}
        throw new IllegalArgumentException("Expected an absolute HTTP or HTTPS URL");
    }
    private static String color(String value) {
        if(!value.matches("#[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Expected a #RRGGBB color");
        return value;
    }
    public static WebSettings read(ConfigurationSection config,String folder,String file,String defaultSite,String defaultTitle) {
        if(config.contains("web",true)&&!config.isConfigurationSection("web"))
            throw new IllegalArgumentException("web must be a configuration section");
        if(config.contains("web.show-button")&&!config.isBoolean("web.show-button"))
            throw new IllegalArgumentException("web.show-button must be true or false");
        var dir=text(config,"directory",folder);
        if(!dir.matches("[a-z0-9][a-z0-9_-]{0,63}")||java.util.Set.of("assets","maps","data","lang").contains(dir))
            throw new IllegalArgumentException("Choose a dedicated web.directory using lowercase letters, digits, hyphens or underscores");
        var base=url(text(config,"public-url",""));
        if(base.contains("?")||base.contains("#"))throw new IllegalArgumentException("web.public-url must be a BlueMap root URL");
        var page=base.isBlank()?"":base.replaceFirst("/+$","")+"/"+dir+"/"+file;
        String title=text(config,"page-title",defaultTitle);
        return new WebSettings(dir,page,text(config,"site-name",defaultSite),title,text(config,"button-label",title),
            url(text(config,"logo-url","")),url(text(config,"guide-url","")),text(config,"guide-label","Player guide"),
            color(text(config,"accent-color","#6cc349")),color(text(config,"link-color","#a0e080")),config.getBoolean("web.show-button",true));
    }
    public String page(String file) {
        return url.isEmpty() ? "/"+directory+"/"+file : url;
    }
    public static String escape(String s) {
        return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");
    }
    public String html(String html,String defaultTitle) {
        String icon=logo.isEmpty()?"<span class=\"gem\"></span>":"<img width=\"32\" height=\"32\" alt=\"\" src=\""+escape(logo)+"\">";
        String help=guide.isEmpty()?"":"<a id=\"guide\" href=\""+escape(guide)+"\" target=\"_blank\" rel=\"noopener noreferrer\">"+escape(guideLabel)+"</a>";
        if(!defaultTitle.equals(title))html=html.replaceFirst("(?s)<h1>.*?</h1>",Matcher.quoteReplacement("<h1 class=\"custom-title\">"+escape(title)+"</h1>"));
        html=html.replaceFirst("<title>.*?</title>",Matcher.quoteReplacement("<title>"+escape(title)+" | "+escape(site)+"</title>"));
        html=html.replaceFirst("<header><div><b>.*?</b>",Matcher.quoteReplacement("<header><div><b>"+icon+escape(site)+"</b>"));
        return html.replace("<!-- server-guide -->",help);
    }
    public static String versionAssets(String html,java.util.Map<String,byte[]> assets,String stem) {
        for(String extension:java.util.List.of(".css",".js")){
            String asset=stem+extension;
            String version=Integer.toHexString(java.util.Arrays.hashCode(assets.get(asset)));
            html=html.replace("\""+asset+"\"","\""+asset+"?v="+version+"\"");
        }
        return html;
    }
    public String css(String css,Path folder) throws IOException {
        Path custom=folder.resolve("custom.css");
        String extra;
        try {
            extra=Files.notExists(custom)?"":Files.readString(custom);
        } catch(IOException ex) {
            throw new IOException("Cannot read custom.css. Check the file and its UTF-8 encoding.",ex);
        }
        return css.replace("#6cc349","__ACCENT_COLOR__").replace("#a0e080",link).replace("__ACCENT_COLOR__",accent)
            +"\nheader b,.custom-title,#guide{overflow-wrap:anywhere}header b{min-width:0}header b>*{flex-shrink:0}#guide{color:var(--link)}header b img{object-fit:contain}header a{flex-shrink:0}.custom-title{width:auto}header>div{height:auto;min-height:80px;padding-block:8px}@media(max-width:700px){header>div{min-height:62px}}\n"
            +extra;
    }
    public String buttonScript(String script,String folder,String label) {
        String encoded=new com.google.gson.Gson().toJson(button);
        return script.replace("/* button visibility */",showButton?"":"return;").replace(folder+"/",directory+"/")
            .replace("#a0e080",link).replace("'"+label+"'",encoded).replace("\""+label+"\"",encoded);
    }
}
