package com.dirtypeanut.tradedirectory;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import static com.dirtypeanut.tradedirectory.Directory.*;
import static com.dirtypeanut.tradedirectory.TradeSearch.*;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.format.NamedTextColor.*;

final class TradeChat {
    private static final int PAGE_SIZE = 5;
    private static final List<String> QUERY = List.of("search","buy","sell","open");

    static boolean permitted(CommandSender sender, String action) {
        return switch (action) {
            case "status", "reload" -> sender.hasPermission(Identity.ID + "." + action);
            default -> false;
        };
    }

    private static List<String> actions(CommandSender sender,boolean commissions) {
        var result = new ArrayList<String>();
        if (sender.hasPermission("tradedirectory.use")) {
            result.addAll(QUERY);
            if (sender instanceof Player) result.addAll(List.of("browse","list"));
        }
        if (commissions && !Commissions.actions(sender).isEmpty()) result.add("commission");
        if (permitted(sender,"status")) result.add("status");
        if (permitted(sender,"reload")) result.add("reload");
        result.add("help");
        return result;
    }

    static List<String> complete(CommandSender sender,String[] args,TradeSearch index,boolean commissions) {
        if (args.length==0) return List.of();
        var allowed = actions(sender,commissions);
        String prefix = args[args.length-1].toLowerCase(Locale.ROOT);
        String action = args[0].toLowerCase(Locale.ROOT);
        if (args.length>1) {
            if (!allowed.contains(action)) return List.of();
            if (args.length==2 && QUERY.contains(action) && index!=null) return index.suggest(action,prefix);
            if (args.length!=2) return List.of();
            allowed = switch (action) {
                case "commission" -> Commissions.actions(sender);
                case "reload" -> List.of("web");
                case "list" -> List.of("homes");
                default -> List.of();
            };
        }
        return allowed.stream().filter(a -> a.startsWith(prefix)).toList();
    }

    private static void help(CommandSender sender,List<String> allowed) {
        sender.sendMessage(text("/bmtrades",GOLD));
        if (allowed.contains("search")) {
            sender.sendMessage(text("search <term>  ",AQUA).append(text("Find matching trades",WHITE)));
            sender.sendMessage(text("buy [item]  ·  sell [item]  ",AQUA).append(text(
                sender instanceof Player ? "Omit the item to use your main hand" : "Specify an item",WHITE)));
            if (allowed.contains("browse")) sender.sendMessage(text("browse  ",AQUA).append(text("Nearby merchants",WHITE)));
            if (allowed.contains("browse")) sender.sendMessage(text("[Locate]  ",GREEN).append(text("Highlight a nearby merchant for yourself",WHITE)));
            if (allowed.contains("list")) sender.sendMessage(text("list homes  ",AQUA).append(text("Your registered Homes",WHITE)));
            sender.sendMessage(text("open [term]  ",AQUA).append(text("Open the web directory",WHITE)));
        }
        if (allowed.contains("commission"))
            sender.sendMessage(text("commission  ",AQUA).append(text(String.join(" · ",Commissions.actions(sender)),WHITE)));
        if (allowed.contains("status")) sender.sendMessage(text("status  ",AQUA).append(text("Check integrations",WHITE)));
        if (allowed.contains("reload")) {
            sender.sendMessage(text("reload  ",AQUA).append(text("Reload trade settings",WHITE)));
            sender.sendMessage(text("reload web  ",AQUA).append(text("Update the map and directory pages from a staged JAR",WHITE)));
        }
        if (allowed.size()==1) sender.sendMessage("No trade commands are available to you.");
    }

    record Request(String query,int page) {
        static Request parse(String[] args) {
            int end = args.length;
            int page = 1;
            for (int i=1;i<args.length;i++) {
                if (!args[i].equalsIgnoreCase("--page")) continue;
                if (args[0].equalsIgnoreCase("open") || i!=args.length-2 || !args[i+1].matches("[1-9][0-9]{0,7}")) return null;
                page = Integer.parseInt(args[i+1]);
                end = i;
                break;
            }
            String query = String.join(" ",Arrays.copyOfRange(args,1,end)).strip();
            if (query.length()>180 || (!query.isEmpty() && query.replace('_',' ').isBlank()) || query.chars().anyMatch(Character::isISOControl)) return null;
            return new Request(query,page);
        }
    }

    record Lookup(String action,Request request,Item held,Origin origin) {
        List<Hit> run(TradeSearch index) {
            return index.find(action,request.query(),held,origin);
        }
    }

    static void execute(CommandSender sender,String action,String[] args,Settings settings,TradeSearch index,
                        boolean commissions,java.util.function.Consumer<Lookup> submit) {
        var allowed = actions(sender,commissions);
        if (action.equals("help")) { help(sender,allowed); return; }
        if (!allowed.contains(action)) {
            sender.sendMessage(QUERY.contains(action)||action.equals("browse")
                ? "You can't use that command here." : "Unknown action. Use /bmtrades help.");
            return;
        }
        var request = Request.parse(args);
        if (request==null) {
            sender.sendMessage(action.equals("open") ? "/bmtrades open [term]" : "Use a short query and an optional --page <number>.");
            return;
        }
        String query = request.query();
        if (action.equals("open")) {
            sender.sendMessage(directory(settings,query.replace('_',' ')));
            return;
        }
        if (action.equals("search") && query.isBlank()) { sender.sendMessage("/bmtrades search <term>"); return; }
        boolean browse = action.equals("browse");
        if (browse && !query.isBlank()) { sender.sendMessage("/bmtrades browse"); return; }
        if (index==null) { sender.sendMessage("Trade directory is waiting for an update."); return; }
        Origin origin = null;
        Item held = null;
        if (sender instanceof Player player) {
            var location = player.getLocation();
            origin = new Origin(player.getWorld().getName(),location.getBlockX(),location.getBlockY(),location.getBlockZ());
            if (!browse && query.isBlank()) {
                var stack = player.getInventory().getItemInMainHand();
                if (stack.getType().isAir()) { sender.sendMessage("Hold an item or enter its name."); return; }
                held = item(stack);
            }
        } else if (query.isBlank()) { sender.sendMessage("/bmtrades "+action+" <item>"); return; }

        submit.accept(new Lookup(action,request,held,origin));
    }

    static List<Home> owned(Collection<SignRecord> signs,UUID id,int radius) {
        return signs.stream().filter(s -> id.equals(s.owner())).map(s -> s.home(radius))
            .sorted(Comparator.comparing(Home::label,String.CASE_INSENSITIVE_ORDER).thenComparing(Home::map)
                .thenComparingInt(Home::x).thenComparingInt(Home::z)).toList();
    }

    static void homes(CommandSender sender,String[] args,Settings settings,TradeSearch index,
                      Collection<SignRecord> signs,int radius,Commissions commissions) {
        if (!(sender instanceof Player player) || !actions(sender,commissions!=null).contains("list")) {
            sender.sendMessage("You can't use that command here.");
            return;
        }
        Request request = Request.parse(args);
        if (request==null || !request.query().equalsIgnoreCase("homes")) {
            sender.sendMessage("/bmtrades list homes [--page <number>]");
            return;
        }
        UUID id = player.getUniqueId();
        var homes = owned(signs,id,radius);
        if (homes.isEmpty()) { sender.sendMessage("You have no registered Homes."); return; }
        int page = request.page(), pages = Math.ceilDiv(homes.size(),PAGE_SIZE);
        if (page>pages) { sender.sendMessage("Choose a page from 1 to "+pages+"."); return; }
        sender.sendMessage(text("Your Homes  ·  "+page+"/"+pages,GOLD).append(text("  ·  "+radius+" block radius",GRAY)));
        sender.sendMessage(text("Commissions  ",AQUA).append(text(commissions==null?"disabled":commissions.eligibility(id),WHITE)));
        int start = (page-1)*PAGE_SIZE;
        for (Home h : homes.subList(start,Math.min(start+PAGE_SIZE,homes.size()))) {
            Counts c = index==null ? null : index.counts(h);
            String summary = index==null ? "Awaiting directory update" : c==null ? "Outside the current directory"
                : "Listed villagers "+c.villagers()+"  ·  Shops "+c.shops();
            Component line = text(shorten(h.label(),36),GREEN)
                .append(text("  "+h.map()+" "+h.x()+", "+h.y()+", "+h.z(),GRAY))
                .append(Component.newline()).append(text(summary,WHITE)).hoverEvent(text(h.label()));
            if (c!=null && !settings.web().url().isEmpty() && settings.maps().containsKey(h.map()))
                line = line.clickEvent(ClickEvent.openUrl(mapUrl(settings,h.map(),h.x(),h.y(),h.z())));
            sender.sendMessage(line);
        }
        String command = "/bmtrades list homes --page ";
        if (page>1) sender.sendMessage(pageLink("← Previous",command,page-1));
        if (page<pages) sender.sendMessage(pageLink("Next →",command,page+1));
    }

    static void results(CommandSender sender,Settings settings,Lookup lookup,List<Hit> hits,
                        java.util.function.Function<Hit,Component> link) {
        String action = lookup.action();
        boolean browse = action.equals("browse");
        Item held = lookup.held();
        String query = lookup.request().query();
        if (hits.isEmpty()) {
            sender.sendMessage(browse ? "No published merchants in this world." : "No matching trades.");
            return;
        }
        int pages = Math.ceilDiv(hits.size(),PAGE_SIZE);
        int page = lookup.request().page();
        if (page>pages) { sender.sendMessage("Choose a page from 1 to "+pages+"."); return; }
        String heading = browse ? "Nearby merchants" : title(action)+" "+(held==null ? query.replace('_',' ') : held.name());
        sender.sendMessage(text(shorten(heading,44),GOLD).append(text("  ·  "+hits.size()+(hits.size()==1 ? " result  ·  " : " results  ·  ")+page+"/"+pages,GRAY)));
        int start = (page-1)*PAGE_SIZE;
        for (var hit : hits.subList(start,Math.min(start+PAGE_SIZE,hits.size()))) {
            Component row = render(hit,settings);
            Component locate = link.apply(hit);
            sender.sendMessage(locate.equals(Component.empty()) ? row : Component.empty().append(locate).append(row));
        }
        String command = "/bmtrades "+action+(query.isEmpty() ? "" : " "+query)+" --page ";
        Component footer = Component.empty();
        if (page>1) footer = footer.append(pageLink("← Previous",command,page-1));
        if (page<pages) footer = footer.append(pageLink("Next →",command,page+1));
        sender.sendMessage(footer.append(directory(settings,held==null ? query.replace('_',' ') : held.name())));
    }

    private static Component pageLink(String label,String command,int page) {
        return text(label+"  ",GOLD).clickEvent(ClickEvent.runCommand(command+page));
    }

    private static Component directory(Settings settings,String query) {
        String target = settings.search(query);
        return settings.web().url().isEmpty() ? text("BlueMap · "+shorten(target,72),GRAY).hoverEvent(text(target))
            : text("Open directory",GREEN).clickEvent(ClickEvent.openUrl(target)).hoverEvent(text(target));
    }

    private static String shorten(String s,int limit) {
        return s.codePointCount(0,s.length())<=limit ? s : s.substring(0,s.offsetByCodePoints(0,limit-1))+"…";
    }

    private static String description(Item item) {
        String details = String.join(", ",item.info());
        String name = item.name().isBlank() ? title(item.id()) : clean(item.name());
        if (!details.isBlank()) name = item.id().equals("enchanted_book") && name.equals("Enchanted Book") ? details : name+" ("+details+")";
        return (item.count()>1 ? item.count()+"× " : "")+name;
    }

    static String mapUrl(Settings settings,Entry e) {
        return mapUrl(settings,e.map(),e.x(),e.y(),e.z());
    }

    private static String mapUrl(Settings settings,String world,int x,int y,int z) {
        String id = URLEncoder.encode(settings.maps().get(world),StandardCharsets.UTF_8).replace("+","%20");
        return URI.create(settings.web().url()).resolve("../")+"#"+id+":"+x+":"+y+":"+z+":85:0:0:0:0:flat";
    }

    static Component render(Hit hit,Settings settings) {
        Merchant m = hit.merchant();
        Entry e = m.entry();
        String world = settings.labels().getOrDefault(e.map(),e.map());
        String coords = world+" "+e.x()+", "+e.y()+", "+e.z();
        String place = !m.home().isBlank() ? m.home() :
            e.kind().equals("Villager") && !e.owner().isBlank() ? e.owner() : m.title();
        String trade, summary;
        if (hit.offer()==null) {
            int count = e.offers().size();
            trade = summary = shorten(m.title(),30)+" · "+count+(count==1 ? " trade" : " trades");
        } else {
            var pay = hit.offer().pay().stream().map(TradeChat::description).toList();
            String get = description(hit.offer().get());
            trade = String.join(" + ",pay)+" → "+get;
            // Keep every cost and the result visible even for custom names or multiple effects.
            int limit = pay.size()==1 ? 22 : 14;
            summary = String.join(" + ",pay.stream().map(p -> shorten(p,limit)).toList())+" → "+shorten(get,26);
        }
        long age = Math.max(0,(System.currentTimeMillis()-e.seen())/60000);
        String detail = shorten(m.title(),120)+"\n"+(place.equals(m.title()) ? "" : place+"\n")+coords+"\n"+trade+"\nLast seen "+
            (e.seen()==0 ? "unknown" : age==0 ? "just now" : age+" min ago");
        Component line = text(summary,WHITE);
        if (hit.distance()>MerchantLocator.RANGE && (hit.offer()!=null || !m.home().isBlank())) line = line.append(text("  "+shorten(place,20),AQUA));
        line = line.append(text("  "+(Double.isFinite(hit.distance()) ? Math.round(hit.distance())+"m" : world),GRAY));
        line = switch (hit.stock()) {
            case AVAILABLE -> line;
            case CLOSED -> line.append(text("  Closed",RED));
            case SOLD_OUT -> line.append(text("  Sold\u00a0out",RED));
            case UNKNOWN -> line.append(text("  Stock\u00a0unknown",YELLOW));
        };
        if (!settings.web().url().isEmpty()) line = line.clickEvent(ClickEvent.openUrl(mapUrl(settings,e)));
        return line.hoverEvent(text(shorten(detail,1200)));
    }
}
