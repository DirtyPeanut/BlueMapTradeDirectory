package com.dirtypeanut.tradedirectory;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import static com.dirtypeanut.tradedirectory.CommissionLedger.*;

/** Failed batches stay on disk, in order per account. A successful replay and
 * its ID share one atomic account write, so interrupted cleanup is safe. */
final class CommissionQueue {
    private record Batch(UUID id, List<Credit> credits) {}
    private final CommissionLedger ledger;
    private final Path folder;
    private final BiConsumer<String,Exception> error;
    private final Map<UUID,List<Credit>> waiting=new LinkedHashMap<>();
    private final Map<UUID,Long> first=new HashMap<>();
    private final Map<UUID,Long> blocked=new LinkedHashMap<>();
    private final Set<UUID> stalled=new HashSet<>();
    private static final int MEMORY_LIMIT=1024;

    CommissionQueue(Path folder,CommissionLedger ledger,BiConsumer<String,Exception> error){
        this.folder=folder;
        this.ledger=ledger;
        this.error=error;
        if(Files.notExists(folder))return;
        try(var dirs=Files.list(folder)){
            for(var dir:dirs.filter(p->Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)).toList()){
                var name=dir.getFileName().toString();
                if(!name.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"))continue;
                var owner=UUID.fromString(name);
                try(var files=Files.list(dir)){
                    var indices=files.filter(CommissionQueue::batchFile).mapToLong(CommissionQueue::index).summaryStatistics();
                    if(indices.getCount()>0){
                        first.put(owner,indices.getMin());
                        blocked.put(owner,indices.getMax());
                    }
                }
            }
        }catch(IOException ex){throw new IllegalStateException("Cannot read commission retries",ex);}
    }
    private static boolean batchFile(Path p){
        return p.getFileName().toString().matches("[1-9][0-9]{0,17}[.]json");
    }
    private static long index(Path p){
        var name=p.getFileName().toString();
        return Long.parseLong(name.substring(0,name.length()-5));
    }
    void add(UUID owner,Credit credit){
        var list=waiting.computeIfAbsent(owner,id->new ArrayList<>());
        if(list.size()>=MEMORY_LIMIT && stalled.contains(owner)){
            if(list.size()==MEMORY_LIMIT){
                error.accept("storage unavailable for "+owner,new IOException("Retry storage full. Further credits suspended until storage recovers."));
                list.add(credit);
            }
            return;
        }
        list.add(credit);
    }
    boolean unsaved(){return !waiting.isEmpty();}
    private void apply(UUID owner,List<Credit> credits,UUID replay)throws IOException{
        var account=ledger.read(owner);
        if(replay!=null&&replay.equals(account.lastReplay()))return;
        for(var c:credits)account=account.earn(c.policy(),c.token(),c.buyer(),c.sale());
        ledger.save(owner,replay==null?account:account.replayed(replay));
    }
    void flush(){
        for(var it=waiting.entrySet().iterator();it.hasNext();){
            var entry=it.next();
            UUID owner=entry.getKey();
            if(stalled.contains(owner))continue;
            if(!blocked.containsKey(owner)){
                try{
                    apply(owner,entry.getValue(),null);
                    it.remove();
                    continue;
                }catch(Exception ex){
                    blocked.put(owner,0L);
                    error.accept("credit for "+owner,ex);
                }
            }
            try{
                long next=Math.incrementExact(blocked.get(owner));
                ledger.write(folder.resolve(owner.toString()).resolve(next+".json"),new Batch(UUID.randomUUID(),entry.getValue()));
                blocked.put(owner,next);
                it.remove();
            }catch(Exception ex){stalled.add(owner);error.accept("retry storage for "+owner,ex);}
        }
    }
    void retry(){
        for(var it=blocked.keySet().iterator();it.hasNext();){
            var owner=it.next();
            var dir=folder.resolve(owner.toString());
            try{
                long next=first.getOrDefault(owner,1L),last=blocked.get(owner);
                for(int i=0;i<16 && next<=last;i++){
                    var file=dir.resolve(next+".json");
                    if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))throw new IOException("Missing retry batch "+file);
                    var batch=new com.google.gson.Gson().fromJson(Files.readString(file),Batch.class);
                    apply(owner,batch.credits,Objects.requireNonNull(batch.id));
                    Files.delete(file);
                    first.put(owner,++next);
                }
                if(next>last){
                    first.remove(owner);
                    it.remove();
                }
            }catch(Exception ex){error.accept("retry for "+owner,ex);}
        }
        stalled.clear();
        flush();
    }
}
