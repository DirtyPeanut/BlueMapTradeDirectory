package com.dirtypeanut.tradedirectory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.configuration.file.YamlConfiguration;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.dirtypeanut.tradedirectory.CommissionLedger.*;

class CommissionTest {
    @org.junit.jupiter.api.Test void offlineEarningsRequireAMatchingGrant(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var path=folder.resolve("owner.txt");
        assertFalse(Commissions.offlineEligible(path,PermissionDefault.TRUE,true));
        java.nio.file.Files.writeString(path,"TRUE:true:false");
        assertFalse(Commissions.offlineEligible(path,PermissionDefault.TRUE,true));
        java.nio.file.Files.writeString(path,"TRUE:true:true");
        assertTrue(Commissions.offlineEligible(path,PermissionDefault.TRUE,true));
        assertFalse(Commissions.offlineEligible(path,PermissionDefault.OP,true));
        assertFalse(Commissions.offlineEligible(path,PermissionDefault.TRUE,false));
        java.nio.file.Files.writeString(path,"FALSE:false:true");
        assertTrue(Commissions.offlineEligible(path,PermissionDefault.FALSE,false));
    }

    private final UUID buyer=UUID.randomUUID(),owner=UUID.randomUUID();
    private final CommissionPolicy rules=new CommissionPolicy(true,false,PermissionDefault.TRUE,5,64,16);
    private final String day="2026-12-29";

    private Purchase sale(String day,String home,int cost){
        return new Purchase(java.time.Instant.parse(day+"T12:00:00Z").toEpochMilli(),"Alex","enchanted_book","Mending",1,cost,home);
    }
    @Test void boundedHistoryIncludesCappedPurchases(){
        var account=Account.empty();
        for(int i=1;i<=110;i++)account=account.earn(rules,"home",buyer,sale(day,"Market "+i,20));
        assertEquals(100,account.history().size());
        assertEquals("Market 110",account.history().getFirst().sale().home());
        assertEquals("Market 11",account.history().getLast().sale().home());
        assertEquals(0,account.history().getFirst().commission());
        assertEquals(100,account.history().getLast().commission());
        assertEquals(1600,account.balance());
        assertEquals(account.history(),account.reserve(4).history());
    }

    @Test void groupedSalesRespectCapsAndBoundaries(){
        var sale=sale(day,"Market",20);
        var capped=new CommissionPolicy(true,false,PermissionDefault.TRUE,5,64,1);
        var first=Account.empty().earn(capped,"A",buyer,sale);
        var twice=first.earn(capped,"A",buyer,sale);
        assertEquals(1,twice.history().size());
        assertEquals(2,twice.history().getFirst().trades());
        assertEquals(100,twice.history().getFirst().commission());
        assertEquals(100,twice.balance());
        assertEquals(2,first.earn(capped,"B",buyer,sale).history().size());
        assertEquals(2,first.earn(capped,"A",owner,sale).history().size());
        assertEquals(2,first.earn(capped,"A",buyer,sale(day,"Market",19)).history().size());
        for(int elapsed:List.of(59_999,60_000)){
            var later=new Purchase(sale.at()+elapsed,"Alex","enchanted_book","Mending",1,20,"Market");
            assertEquals(elapsed<60_000?1:2,first.earn(capped,"A",buyer,later).history().size());
        }
    }

    @Test void retrySurvivesRestartAndInterruptedCleanup(@TempDir Path dir)throws Exception{
        var ledger=new CommissionLedger(dir);
        var retry=dir.resolve("retry");
        var errors=new ArrayList<Exception>();
        var queue=new CommissionQueue(retry,ledger,(msg,ex)->errors.add(ex));
        var corrupt=dir.resolve(owner+".json");
        Files.writeString(corrupt,"broken");
        var credit=new Credit(buyer,"A",sale(day,"Market",20),rules);
        queue.add(owner,credit);
        queue.flush();
        queue.add(owner,credit);
        queue.add(buyer,credit);
        queue.flush();
        assertEquals(1,errors.size());
        assertEquals(100,ledger.read(buyer).balance());
        assertFalse(queue.unsaved());
        Files.delete(corrupt);
        var batch=retry.resolve(owner.toString()).resolve("2.json");
        var bytes=Files.readAllBytes(batch);
        Files.createDirectories(retry.resolve("backup"));
        Files.writeString(batch.resolveSibling("notes.json"),"{}");
        new CommissionQueue(retry,ledger,(msg,ex)->fail(msg,ex)).retry();
        assertEquals(200,ledger.read(owner).balance());
        Files.write(batch,bytes);
        new CommissionQueue(retry,ledger,(msg,ex)->fail(msg,ex)).retry();
        assertFalse(Files.exists(batch));
        assertEquals(200,ledger.read(owner).balance());
        assertEquals(2,ledger.read(owner).history().getFirst().trades());
    }

    @Test void savedReceiptRequiresNewTokenAndCompleteFile(@TempDir Path dir)throws Exception{
        Path file=dir.resolve("player.dat");
        String token=UUID.randomUUID().toString();
        assertFalse(Commissions.savedReceipt(file,"key",token));
        try(var out=new java.io.DataOutputStream(new java.util.zip.GZIPOutputStream(Files.newOutputStream(file)))){
            out.write(new byte[8190]);
            out.writeByte(8);
            out.writeUTF("key");
            out.writeUTF(token);
        }
        assertTrue(Commissions.savedReceipt(file,"key",token));
        assertFalse(Commissions.savedReceipt(file,"key",UUID.randomUUID().toString()));
        byte[] bytes=Files.readAllBytes(file);
        Files.write(file,Arrays.copyOf(bytes,bytes.length-4));
        assertThrows(java.io.IOException.class,()->Commissions.savedReceipt(file,"key",token));
    }

    @Test void capsAndFractions(){
        var account=Account.empty().earn(rules,"first",buyer,sale(day,"Market",1));
        assertEquals(5,account.balance());
        assertSame(account,account.reserve(20));
        account=account.earn(rules,"second",buyer,sale(day,"Outpost",320));
        assertEquals(1600,account.balance());
        assertEquals(1595,account.homes().get("second").total());
        assertEquals(account.balance(),account.earn(rules,"first",buyer,sale(day,"Market",20)).balance());
        for(int i=0;i<5;i++)account=account.earn(rules,"first",UUID.randomUUID(),sale(day,"Renamed",320));
        assertEquals(6400,account.balance());
        assertEquals("Renamed",account.homes().get("first").label());
        assertEquals(6400,account.reserve(64).today());
        account=account.earn(rules,"first",buyer,sale("2026-12-30","Renamed",1));
        assertEquals(6405,account.balance());
        assertEquals(5,account.today());
        assertEquals(1,account.customers().size());
        assertEquals(5000,new CommissionPolicy(true,false,PermissionDefault.OP,5,0,0).credit(1000,7000,6000));
    }

    @Test void crashRecoveryAndPartialInventory(@TempDir Path dir)throws Exception{
        var ledger=new CommissionLedger(dir);
        var before=ledger.read(owner).earn(rules,"key",buyer,sale(day,"Test",55));
        assertSame(before,before.reserve(0));
        var reserved=before.reserve(1);
        ledger.save(owner,reserved);
        var recovered=new CommissionLedger(dir).read(owner);
        assertEquals(reserved,recovered);
        assertThrows(IllegalStateException.class,()->recovered.reserve(1));
        assertEquals(before,recovered.settle(null));
        var paid=recovered.settle(reserved.pending().id().toString());
        assertEquals(175,paid.balance());
        assertSame(paid,paid.settle(null));
        assertEquals(75,paid.reserve(100).balance());
        assertEquals(275,paid.today());
        Files.writeString(dir.resolve(owner+".json"),"corrupt");
        assertThrows(RuntimeException.class,()->ledger.read(owner));
    }

    @Test void radiusAndDefaults()throws Exception{
        var c=YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(getClass().getResourceAsStream("/config.yml")));
        var s=Settings.read(c);
        assertEquals(64,s.grouping());
        assertEquals(new CommissionPolicy(false,false,PermissionDefault.OP,5,64,16),s.commissions());
        for(var key:List.of("commissions.rate","commissions.daily-limit","commissions.daily-customer-limit","grouping-radius")){
            var old=c.get(key);
            c.set(key,-1);
            assertThrows(IllegalArgumentException.class,()->Settings.read(c));
            c.set(key,old);
        }
        c.set("commissions.rate",101);
        assertThrows(IllegalArgumentException.class,()->Settings.read(c));
    }

    Directory.SignRecord sign(String map,int x,int y,int z){
        return new Directory.SignRecord(map,x,y,z,"FRONT",owner,"Alex","Home","token",Directory.Kind.HOME);
    }
    @Test void firstHomeReservesBoundaryInSameWorld(){
        var a=sign("world",0,100,0);
        var b=sign("world",129,-32,0);
        assertTrue(Directory.covers(a,"world",64,0,64));
        assertFalse(Directory.covers(a,"world",64,1,64));
        assertNull(Directory.conflict(List.of(a),"world:0:100:0","world",0,0,64));
        assertDoesNotThrow(()->Directory.validateSpacing(List.of(a,b,sign("nether",0,100,0)),64));
        assertThrows(IllegalArgumentException.class,()->Directory.validateSpacing(List.of(a,b),65));
        assertThrows(IllegalArgumentException.class,()->Directory.validateSpacing(List.of(a,sign("world",128,-32,0)),64));
        assertThrows(IllegalArgumentException.class,()->Directory.validateSpacing(List.of(a,sign("world",88,-32,88)),64));
    }
}
