package com.dirtypeanut.tradedirectory;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

/** Private per-owner accounts. Amounts are hundredths of an emerald.
 * All mutations run on the server thread. No player data enters the web feed. */
final class CommissionLedger {
    static final int HISTORY_LIMIT=100;
    record Purchase(long at, String customer, String material, String item, int quantity, int spent, String home) {
        String day(){return java.time.Instant.ofEpochMilli(at).atOffset(java.time.ZoneOffset.UTC).toLocalDate().toString();}
    }
    record Transaction(UUID buyer, String token, Purchase sale, int trades, long commission) {
        boolean matches(UUID id, String home, Purchase next){
            return buyer.equals(id) && token.equals(home) && sale.home.equals(next.home)
                && sale.item.equals(next.item) && sale.material.equals(next.material)
                && sale.quantity==next.quantity && sale.spent==next.spent
                && sale.customer.equals(next.customer) && sale.day().equals(next.day())
                && next.at>=sale.at && next.at-sale.at<60_000;
        }
    }
    record Credit(UUID buyer, String token, Purchase sale, CommissionPolicy policy) {}
    record Income(String label, long total) {}
    record Receipt(UUID id, int count) {}
    record Account(long balance, Map<String,Income> homes, String date, long today,
                   Map<UUID,Long> customers, Receipt pending, List<Transaction> history, UUID lastReplay) {
        Account {
            history=List.copyOf(history);
            homes=Map.copyOf(homes);
            customers=Map.copyOf(customers);
            LocalDate.parse(date);
            for(var row:history){
                var sale=Objects.requireNonNull(row.sale);
                if(row.trades<1||row.commission<0||row.buyer==null||row.token==null||
                   sale.customer==null||sale.material==null||sale.item==null||sale.home==null||
                   sale.quantity<1||sale.spent<1)throw new IllegalArgumentException("Invalid sale");
            }
            if(balance<0||today<0||customers.values().stream().anyMatch(n->n<0)
                    ||customers.values().stream().mapToLong(Long::longValue).sum()!=today
                    ||homes.values().stream().anyMatch(i->i.label==null||i.total<0)
                    ||pending!=null&&(pending.id==null||pending.count<=0))
                throw new IllegalArgumentException("Invalid commission account");
        }
        static Account empty(){return new Account(0,Map.of(),"1970-01-01",0,Map.of(),null,List.of(),null);}
        Account earn(CommissionPolicy policy, String token, UUID buyer, Purchase sale){
            if(!policy.enabled()||sale.spent<=0)return this;
            String day=sale.day();
            boolean same=date.equals(day);
            long used=same?today:0, byBuyer=same?customers.getOrDefault(buyer,0L):0;
            long amount=policy.credit(sale.spent,used,byBuyer);
            var recent=new ArrayList<Transaction>();
            var head=history.isEmpty()?null:history.getFirst();
            boolean merge=head!=null && head.matches(buyer,token,sale);
            recent.add(merge
                ?new Transaction(buyer,token,head.sale,Math.incrementExact(head.trades),Math.addExact(head.commission,amount))
                :new Transaction(buyer,token,sale,1,amount));
            recent.addAll(history.subList(merge?1:0,Math.min(history.size(),merge?HISTORY_LIMIT:HISTORY_LIMIT-1)));
            var daily=same?new HashMap<>(customers):new HashMap<UUID,Long>();
            if(amount>0)daily.put(buyer,Math.addExact(byBuyer,amount));
            var byHome=new TreeMap<>(homes);
            var prior=byHome.get(token);
            byHome.put(token,new Income(sale.home,Math.addExact(prior==null?0L:prior.total,amount)));
            return new Account(Math.addExact(balance,amount),byHome,day,Math.addExact(used,amount),daily,pending,recent,lastReplay);
        }
        Account replayed(UUID batch){
            return new Account(balance,homes,date,today,customers,pending,history,batch);
        }
        Account reserve(int capacity){
            if(pending!=null)throw new IllegalStateException("A withdrawal is pending recovery");
            int count=(int)Math.min(capacity,balance/100);
            if(count<=0)return this;
            return new Account(balance-count*100L,homes,date,today,customers,new Receipt(UUID.randomUUID(),count),history,lastReplay);
        }
        Account settle(String savedReceipt){
            if(pending==null)return this;
            long refund=pending.id.toString().equals(savedReceipt)?0:pending.count*100L;
            return new Account(Math.addExact(balance,refund),homes,date,today,customers,null,history,lastReplay);
        }
    }
    private final Path directory;
    private final Gson json=new Gson();
    CommissionLedger(Path directory){this.directory=directory;}
    private Path file(UUID owner){return directory.resolve(owner+".json");}
    Account read(UUID owner) throws IOException {
        var path=file(owner);
        if(Files.notExists(path))return Account.empty();
        return Objects.requireNonNull(json.fromJson(Files.readString(path),Account.class),"Missing account");
    }
    void save(UUID owner, Account account) throws IOException {
        write(file(owner),account);
    }
    void write(Path path,Object data) throws IOException {
        Path directory=path.getParent();
        Files.createDirectories(directory);
        var temp=Files.createTempFile(directory,"ledger-",".tmp");
        try{
            try(var out=new java.io.FileOutputStream(temp.toFile())){
                out.write(json.toJson(data).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(temp);}
    }
    static String display(long amount){
        return java.math.BigDecimal.valueOf(amount,2).toPlainString();
    }
}
