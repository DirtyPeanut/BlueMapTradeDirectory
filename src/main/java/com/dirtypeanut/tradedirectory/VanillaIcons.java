// Shared with DirtyPeanut/BlueMapSignMarkersExtended (MIT).
package com.dirtypeanut.tradedirectory;

import com.google.gson.*;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.zip.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Small off-screen renderer for vanilla item definitions. Never loads client classes. */
final class VanillaIcons {
    private static final int SIZE = 32, COLUMNS = 42;
    private final ZipFile client;
    private final Map<String, BufferedImage> textures = new HashMap<>();
    private final Map<String, JsonObject> models = new HashMap<>();
    private final List<Face> faces = new ArrayList<>();

    private VanillaIcons(ZipFile client) { this.client = client; }

    static void generate(Path source, Path output) throws IOException {
        try (var jar = new ZipFile(source.toFile());
             var zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(output)))) {
            var renderer = new VanillaIcons(jar);
            String prefix = "assets/minecraft/items/";
            var names = jar.stream().map(ZipEntry::getName).filter(n -> n.startsWith(prefix))
                    .map(n -> n.substring(prefix.length()))
                    .filter(n -> n.matches("[a-z0-9_]{1,100}\\.json") && !n.equals("air.json"))
                    .map(n -> n.substring(0, n.length()-5)).sorted().toList();
            if (names.isEmpty() || names.size() > 10000) throw new IOException("Invalid vanilla item catalog");
            var atlas = image(COLUMNS*SIZE, Math.ceilDiv(names.size(), COLUMNS)*SIZE);
            var rendered = new ArrayList<String>();
            var log = System.getLogger(Identity.NAME);
            for (var id : names) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                BufferedImage icon;
                try {
                    icon = renderer.render(id);
                } catch (InterruptedIOException interrupted) {
                    throw interrupted;
                } catch (RuntimeException | IOException e) {
                    log.log(System.Logger.Level.WARNING,"Skipping "+id+": "+e);
                    continue;
                }
                // Keep output failures fatal. Only the model reader may skip an item.
                int index = rendered.size();
                paste(atlas, icon, index%COLUMNS*SIZE, index/COLUMNS*SIZE, SIZE, SIZE);
                png(zip, id+".png", icon);
                rendered.add(id);
            }
            if (rendered.isEmpty()) throw new IOException("No renderable vanilla items");
            png(zip, "atlas.png", atlas.getSubimage(0, 0, COLUMNS*SIZE, Math.ceilDiv(rendered.size(), COLUMNS)*SIZE));
            zip.putNextEntry(new ZipEntry("items.json"));
            zip.write(new Gson().toJson(rendered).getBytes(UTF_8));
            zip.closeEntry();
        }
    }

    private static void png(ZipOutputStream zip, String name, BufferedImage image) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        try (var stream = new MemoryCacheImageOutputStream(zip)) {
            ImageIO.write(image, "png", stream);
        }
        zip.closeEntry();
    }

    private static String key(String name) { return name.replaceFirst("^minecraft:", ""); }
    private static JsonObject obj(JsonObject o, String field) {
        return o.has(field) ? o.getAsJsonObject(field) : new JsonObject();
    }
    private static String str(JsonObject o, String field, String fallback) {
        return o.has(field) ? o.get(field).getAsString() : fallback;
    }

    private InputStream open(String path) throws IOException {
        var entry = client.getEntry("assets/minecraft/" + path);
        if (entry == null || entry.getSize() > 8_000_000) throw new IOException("Missing or oversized " + path);
        return client.getInputStream(entry);
    }

    private JsonObject json(String path) throws IOException {
        try (var reader = new InputStreamReader(open(path+".json"), UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private JsonObject model(String name, int depth) throws IOException {
        if (depth > 32) throw new IOException("Recursive model " + name);
        if (models.containsKey(name)) return models.get(name);
        if (name.startsWith("builtin/")) return new JsonObject();
        var child = json("models/"+name);
        var result = child.has("parent") ? model(key(child.get("parent").getAsString()), depth+1).deepCopy() : new JsonObject();
        for (var field : child.entrySet()) {
            var k = field.getKey();
            if (k.equals("textures") || k.equals("display")) {
                var merged = obj(result,k);
                obj(child,k).entrySet().forEach(e -> merged.add(e.getKey(), e.getValue()));
                result.add(k,merged);
            } else result.add(k,field.getValue());
        }
        models.put(name,result);
        return result;
    }

    private BufferedImage texture(String name) throws IOException {
        name = key(name);
        if (textures.containsKey(name)) return textures.get(name);
        try (var in = open("textures/"+name+".png")) {
            var img = ImageIO.read(new MemoryCacheImageInputStream(in));
            if (img == null) throw new IOException("Invalid texture "+name);
            if (img.getHeight() > img.getWidth() && !name.startsWith("entity/"))
                img = img.getSubimage(0,0,img.getWidth(),img.getWidth());
            textures.put(name,img);
            return img;
        }
    }

    private static BufferedImage image(int w, int h) {
        return new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
    }

    private static void paste(BufferedImage out, BufferedImage src, int x, int y, int w, int h) {
        Graphics2D g = out.createGraphics();
        try { g.drawImage(src,x,y,w,h,null); } finally { g.dispose(); }
    }

    private static BufferedImage tint(BufferedImage src, int rgb) {
        if ((rgb & 0xffffff) == 0xffffff) return src;
        var out = image(src.getWidth(),src.getHeight());
        for (int y=0;y<src.getHeight();y++) for (int x=0;x<src.getWidth();x++) {
            int c = src.getRGB(x,y), result = c & 0xff000000;
            for (int shift=0;shift<=16;shift+=8)
                result |= ((c>>shift & 255)*(rgb>>shift & 255)/255)<<shift;
            out.setRGB(x,y,result);
        }
        return out;
    }

    private BufferedImage render(String id) throws IOException {
        faces.clear();
        var out = image(SIZE,SIZE);
        draw(out, json("items/"+id).getAsJsonObject("model"));
        if (!faces.isEmpty()) project(out);
        for (int y=0;y<SIZE;y++) for (int x=0;x<SIZE;x++) if (out.getRGB(x,y)>>>24 != 0) return out;
        throw new IOException("Empty icon");
    }

    private void draw(BufferedImage out, JsonObject item) throws IOException {
        switch (key(item.get("type").getAsString())) {
            case "condition" -> draw(out,obj(item,"on_false"));
            case "select" -> draw(out,item.has("fallback") ? obj(item,"fallback") :
                    item.getAsJsonArray("cases").get(0).getAsJsonObject().getAsJsonObject("model"));
            case "range_dispatch" -> draw(out,item.getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonObject("model"));
            case "composite" -> {
                for (var part : item.getAsJsonArray("models")) draw(out,part.getAsJsonObject());
            }
            case "special" -> special(out,obj(item,"model"));
            case "model" -> {
                var m = model(key(item.get("model").getAsString()),0);
                var colors = new ArrayList<Integer>();
                if (item.has("tints")) for (var value : item.getAsJsonArray("tints")) {
                    var t = value.getAsJsonObject();
                    colors.add(t.has("value") ? t.get("value").getAsInt() :
                            t.has("default") ? t.get("default").getAsInt() : 0x91bd59);
                }
                if (m.has("elements") && !m.getAsJsonArray("elements").isEmpty()) {
                    geometry(m,colors,vector(obj(item,"transformation"),"translation", ZERO).scale(16));
                } else {
                    var layers = obj(m,"textures");
                    for (int i=0;layers.has("layer"+i);i++) {
                        var img = texture(layers.get("layer"+i).getAsString());
                        paste(out,i<colors.size()?tint(img,colors.get(i)):img,0,0,SIZE,SIZE);
                    }
                }
            }
            default -> throw new IOException("Unsupported item type "+item.get("type"));
        }
    }

    private static final Vec ZERO = new Vec(0,0,0);
    private record Vec(double x, double y, double z) {
        Vec plus(Vec p) { return new Vec(x+p.x,y+p.y,z+p.z); }
        Vec minus(Vec p) { return new Vec(x-p.x,y-p.y,z-p.z); }
        Vec scale(double s) { return new Vec(x*s,y*s,z*s); }
        Vec cross(Vec p) { return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x); }
        Vec turn(int axis,double angle,boolean rescale) {
            if (angle==0) return this;
            double c=Math.cos(Math.toRadians(angle)), s=Math.sin(Math.toRadians(angle));
            if (rescale) { s/=c; c=1; }
            return switch(axis) {
                case 0 -> new Vec(x,c*y-s*z,s*y+c*z);
                case 1 -> new Vec(c*x+s*z,y,c*z-s*x);
                default -> new Vec(c*x-s*y,s*x+c*y,z);
            };
        }
        Vec rotate(Vec r) { return turn(2,r.z,false).turn(1,r.y,false).turn(0,r.x,false); }
    }

    private static Vec vector(JsonObject o,String name,Vec fallback) {
        if (!o.has(name)) return fallback;
        var a=o.getAsJsonArray(name);
        return new Vec(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble());
    }

    // Each quad is defined by its top left, top right and bottom left texture corners.
    private record Face(Vec a,Vec b,Vec c,BufferedImage texture) {
        double depth() { return b.z+c.z; }
    }
    private static Vec[] corners(String side,Vec lo,Vec hi) {
        double x=lo.x,y=lo.y,z=lo.z,X=hi.x,Y=hi.y,Z=hi.z;
        return switch(side) {
            case "north" -> new Vec[]{new Vec(X,Y,z),new Vec(x,Y,z),new Vec(X,y,z)};
            case "south" -> new Vec[]{new Vec(x,Y,Z),new Vec(X,Y,Z),new Vec(x,y,Z)};
            case "west" -> new Vec[]{new Vec(x,Y,z),new Vec(x,Y,Z),new Vec(x,y,z)};
            case "east" -> new Vec[]{new Vec(X,Y,Z),new Vec(X,Y,z),new Vec(X,y,Z)};
            case "up" -> new Vec[]{new Vec(x,Y,z),new Vec(X,Y,z),new Vec(x,Y,Z)};
            case "down" -> new Vec[]{new Vec(x,y,Z),new Vec(X,y,Z),new Vec(x,y,z)};
            default -> throw new IllegalArgumentException(side);
        };
    }

    private static double[] uv(String side,Vec lo,Vec hi) {
        double x=lo.x,y=lo.y,z=lo.z,X=hi.x,Y=hi.y,Z=hi.z;
        return switch(side) {
            case "north" -> new double[]{16-X,16-Y,16-x,16-y};
            case "south" -> new double[]{x,16-Y,X,16-y};
            case "west" -> new double[]{z,16-Y,Z,16-y};
            case "east" -> new double[]{16-Z,16-Y,16-z,16-y};
            case "up" -> new double[]{x,z,X,Z};
            case "down" -> new double[]{x,16-Z,X,16-z};
            default -> throw new IllegalArgumentException(side);
        };
    }

    private BufferedImage faceTexture(JsonObject textures,JsonObject face,double[] uv) throws IOException {
        JsonElement ref=face.get("texture");
        for (int i=0;i<32 && ref.isJsonPrimitive();i++) {
            String k=ref.getAsString().replaceFirst("^#","");
            if (!textures.has(k)) break;
            ref=textures.get(k);
        }
        var src=texture(ref.isJsonObject()?ref.getAsJsonObject().get("sprite").getAsString():ref.getAsString());
        int[] pixels=new int[4];
        for (int i=0;i<4;i++) {
            double coord=face.has("uv")?face.getAsJsonArray("uv").get(i).getAsDouble():uv[i];
            pixels[i]=(int)Math.rint(coord*(i%2==0?src.getWidth():src.getHeight())/16);
        }
        int w=Math.abs(pixels[2]-pixels[0]), h=Math.abs(pixels[3]-pixels[1]);
        if (w==0 || h==0) return null;
        if (w>1024 || h>1024) throw new IOException("Oversized face");
        int turns=face.has("rotation")?face.get("rotation").getAsInt()/90:0;
        var out=turns%2==0?image(w,h):image(h,w);
        var g=out.createGraphics();
        try {
            g.translate(out.getWidth()/2.,out.getHeight()/2.);
            g.rotate(turns*Math.PI/2);
            g.translate(-w/2.,-h/2.);
            g.drawImage(src,0,0,w,h,pixels[0],pixels[1],pixels[2],pixels[3],null);
        } finally { g.dispose(); }
        return out;
    }

    private void geometry(JsonObject m,List<Integer> colors,Vec offset) throws IOException {
        var gui=vector(obj(obj(m,"display"),"gui"),"rotation",new Vec(30,225,0));
        for (var element : m.getAsJsonArray("elements")) {
            var e=element.getAsJsonObject();
            var lo=vector(e,"from",ZERO);
            var hi=vector(e,"to",ZERO);
            var r=obj(e,"rotation");
            var origin=vector(r,"origin",ZERO);
            int axis="xyz".indexOf(str(r,"axis","x"));
            double angle=r.has("angle")?r.get("angle").getAsDouble():0;
            boolean rescale=r.has("rescale") && r.get("rescale").getAsBoolean();
            for (var entry : obj(e,"faces").entrySet()) {
                var side=entry.getKey();
                var face=entry.getValue().getAsJsonObject();
                var p=corners(side,lo,hi);
                for (int i=0;i<3;i++)
                    p[i]=p[i].minus(origin).turn(axis,angle,rescale).plus(origin).plus(offset).rotate(gui);
                var n=p[1].minus(p[0]).cross(p[2].minus(p[0]));
                if (n.z>=-1e-6) continue;
                var t=faceTexture(obj(m,"textures"),face,uv(side,lo,hi));
                if (t==null) continue;
                int idx=face.has("tintindex")?face.get("tintindex").getAsInt():-1;
                if (idx>=0 && idx<colors.size()) t=tint(t,colors.get(idx));
                n=n.scale(-1/Math.sqrt(n.x*n.x+n.y*n.y+n.z*n.z));
                double light=Math.min(1,.78+.23*n.y-.16*n.x+.04*n.z);
                faces.add(new Face(p[0],p[1],p[2],tint(t,(int)(light*255)*0x010101)));
            }
        }
    }

    private void project(BufferedImage out) {
        var xs=new DoubleSummaryStatistics();
        var ys=new DoubleSummaryStatistics();
        for (var f:faces) for (var p:List.of(f.a,f.b,f.c,f.b.plus(f.c).minus(f.a))) {
            xs.accept(p.x);
            ys.accept(p.y);
        }
        double cx=(xs.getMin()+xs.getMax())/2, cy=(ys.getMin()+ys.getMax())/2;
        double scale=SIZE*.94/Math.max(24,Math.max(xs.getMax()-xs.getMin(),ys.getMax()-ys.getMin()));
        faces.sort(Comparator.comparingDouble(Face::depth));
        var g=out.createGraphics();
        try {
            for (var f:faces) {
                var u=f.b.minus(f.a).scale(scale/f.texture.getWidth());
                var v=f.c.minus(f.a).scale(scale/f.texture.getHeight());
                g.drawImage(f.texture,new AffineTransform(u.x,-u.y,v.x,-v.y,
                        SIZE/2.+(f.a.x-cx)*scale,SIZE/2.-(f.a.y-cy)*scale),null);
            }
        } finally { g.dispose(); }
    }

    private void box(Vec lo,Vec hi,BufferedImage front,BufferedImage side,BufferedImage top) {
        var rotation=new Vec(30,-40,0);
        for (String direction:List.of("south","east","up")) {
            var p=corners(direction,lo,hi);
            var t=switch(direction) {
                case "south" -> tint(front,0xebebeb);
                case "east" -> tint(side,0xaaaaaa);
                default -> top;
            };
            faces.add(new Face(p[0].rotate(rotation),p[1].rotate(rotation),p[2].rotate(rotation),t));
        }
    }

    private static BufferedImage panel(BufferedImage a,int x) {
        var t=image(14,14);
        paste(t,a.getSubimage(x,14,14,5),0,14,14,-5);
        paste(t,a.getSubimage(x,33,14,9),0,9,14,-9);
        return t;
    }

    private static final List<String> DYES=List.of(
            "white","orange","magenta","light_blue","yellow","lime","pink","gray",
            "light_gray","cyan","purple","blue","brown","green","red","black");
    private static final int[] COLORS={0xf9ffff,0xf9801d,0xc74ebd,0x3ab3da,0xfed83d,0x80c71f,0xf38baa,0x474f52,
             0x9d9d97,0x169c9c,0x8932b8,0x3c44aa,0x835432,0x5e7c16,0xb02e26,0x1d1d21};

    // Representative inventory poses for items normally drawn by entity renderers.
    private void special(BufferedImage out,JsonObject model) throws IOException {
        String type=key(model.get("type").getAsString()), name=key(str(model,"texture",""));
        switch (type) {
            case "trident" -> paste(out,texture("item/trident"),0,0,SIZE,SIZE);
            case "chest" -> {
                var a=texture("entity/chest/"+name);
                var t=panel(a,42);
                for (int x=6;x<8;x++) for (int y=4;y<8;y++) t.setRGB(x,y,0xffd9dad0);
                box(new Vec(1,0,1),new Vec(15,14,15),t,panel(a,0),a.getSubimage(14,0,14,14));
            }
            case "shulker_box" -> {
                var a=texture("entity/shulker/"+name);
                var t=image(16,16);
                paste(t,a.getSubimage(0,16,16,8),0,0,16,8);
                paste(t,a.getSubimage(0,56,16,8),0,8,16,8);
                box(ZERO,new Vec(16,16,16),t,t,a.getSubimage(16,0,16,16));
            }
            case "head","player_head" -> {
                String mob=str(model,"kind","steve");
                var a=texture("entity/"+switch(mob) {
                    case "steve" -> "player/wide/steve";
                    case "dragon" -> "enderdragon/dragon";
                    case "wither_skeleton" -> "skeleton/wither_skeleton";
                    default -> mob+"/"+mob;
                });
                int w=mob.equals("dragon")?16:8;
                box(ZERO,new Vec(15,15,15),a.getSubimage(w,w,w,w),a.getSubimage(0,w,w,w),a.getSubimage(w,0,w,w));
            }
            case "banner" -> {
                var a=image(24,36);
                var wood=texture("block/oak_planks");
                paste(a,wood,11,1,2,34);
                paste(a,wood,2,2,20,2);
                int color=COLORS[DYES.indexOf(model.get("color").getAsString())];
                paste(a,tint(texture("entity/banner/banner_base").getSubimage(1,1,20,40),color),3,3,18,26);
                paste(out,a,0,0,SIZE,SIZE);
            }
            case "shield" -> {
                var t=texture("entity/shield/shield_base_nopattern").getSubimage(1,1,12,22);
                box(ZERO,new Vec(13,22,2),t,texture("block/oak_planks"),t);
            }
            case "conduit" -> {
                var t=texture("entity/conduit/base").getSubimage(6,6,6,6);
                box(ZERO,new Vec(12,12,12),t,t,t);
            }
            case "decorated_pot" -> {
                var a=texture("entity/decorated_pot/decorated_pot_side").getSubimage(1,1,14,14);
                box(ZERO,new Vec(14,14,14),a,a,a);
                var t=texture("block/terracotta");
                box(new Vec(4,14,4),new Vec(10,17,10),t,t,t);
            }
            case "copper_golem_statue" -> {
                var a=texture(name.substring(9,name.length()-4));
                String patina=name.replaceFirst(".*copper_golem_?","").replaceFirst("\\.png$","");
                var t=texture("block/"+(patina.isEmpty()?"copper_block":patina+"_copper"));
                box(new Vec(3,0,3),new Vec(11,10,10),t,t,t);
                box(new Vec(1,10,1),new Vec(13,20,13),a.getSubimage(10,10,10,10),t,t);
                for (int x:new int[]{0,11}) box(new Vec(x,2,5),new Vec(x+3,10,8),t,t,t);
                box(new Vec(6,20,6),new Vec(8,24,8),t,t,t);
            }
            default -> throw new IOException("Unknown special model "+type);
        }
    }
}
