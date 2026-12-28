package com.goodcontent.wildfruittrees.gametest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;

/** Direct JDK comparator. No Minecraft, no mutation, no acceptance verdict. */
public final class OriginalEventCompare {
    static String hash(Path p)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));}
    static void completion(OrderedEvents.Capture capture,Path trace,Path log,String expected)throws Exception{
        completion(capture,trace,log,expected,"orange");
    }
    static void requireScope(Properties p,String species)throws IOException{
        if(!species.equals("orange")&&!species.equals("kiwi"))throw new IOException("unsupported observed species");
        if(!species.equals(p.getProperty("observedSpecies"))||!(species+"-v1").equals(p.getProperty("traceScope"))
            ||!("original-"+species+"-blocks-v1").equals(p.getProperty("dictScope"))
            ||!"original-state-v1".equals(p.getProperty("dictSchema"))||!"true".equals(p.getProperty("dictComplete"))
            ||!p.getProperty("dictDigest","").matches("[a-f0-9]{64}")
            ||p.getProperty("profile","").isBlank()
            ||(species.equals("kiwi")?!p.getProperty("profile","").endsWith(":traceScope=kiwi-v1")
                                      :p.getProperty("profile","").contains(":traceScope=")))
            throw new IOException("not the explicit "+species+"-v1 observation scope");
    }
    static Properties readBindings(Path attempt)throws IOException{
        Properties result=new Properties();
        try(var input=Files.newInputStream(attempt.resolve("original-events-bindings.properties"))){
            byte[] bytes=input.readNBytes(65537);
            if(bytes.length>65536)throw new IOException("scope binding exceeds size bound");
            result.load(new ByteArrayInputStream(bytes));
        }catch(IllegalArgumentException malformed){throw new IOException("malformed scope binding properties",malformed);}
        return result;
    }
    static void completion(OrderedEvents.Capture capture,Path trace,Path log,String expected,String species)throws Exception{
        requireScope(capture.metadata(),species);
        if(!expected.matches("[a-f0-9]{64}")||!hash(log).equals(expected))throw new IOException("retained log SHA mismatch");
        Properties p=capture.metadata();Path attempt=trace.toAbsolutePath().normalize().getParent().getParent();
        if(!attempt.getFileName().toString().equals(p.getProperty("nonce"))||!attempt.toString().equals(p.getProperty("attemptDirectory")))throw new IOException("nonce directory binding");
        Properties original=readBindings(attempt);
        for(String key:List.of("nonce","profile","sourceCommit","classHashSetSha256","nativeInputReceiptSha256","attemptDirectory","sourceDirty","traceScope","observedSpecies"))
            if(!Objects.equals(p.getProperty(key),original.getProperty(key)))throw new IOException("binding mismatch: "+key);
        if(!p.getProperty("sourceCommit","").matches("[a-f0-9]{40}")||!p.getProperty("sourceDirty","").equals("false"))throw new IOException("source binding incomplete");
        if(!hash(attempt.resolve("original-events-classes.sha256")).equals(p.getProperty("classHashSetSha256"))
            ||!hash(attempt.resolve("before-own-prepare.properties")).equals(p.getProperty("nativeInputReceiptSha256")))throw new IOException("compiled/input receipt SHA mismatch");
        // Caller-supplied hashes bind bytes, not log authenticity. Correlate the exact
        // actual payload receipt and its later post-assert marker; never trust marker-only logs.
        String receiptPrefix="ORIGINAL_EVENTS path="+trace.toAbsolutePath().normalize()+" ";
        String receipt=receiptPrefix+"sha256="+hash(trace)+" records="+capture.count()
            +" workerRecords="+p.getProperty("workerRecordCount", "missing")+" incomplete=false scopeOutcome=UNPROVEN";
        Pattern receiptPattern=Pattern.compile("(?:^|.*\\s)"+Pattern.quote(receipt)+"\\s*$");
        String marker="GROWTH_SAMPLE "+species+" seed="+p.getProperty("sample")+" pulses="+p.getProperty("lastPulse");
        Pattern markerPattern=Pattern.compile("(?:^|.*\\s)"+Pattern.quote(marker)+"\\s*$");
        int receipts=0,markers=0,receiptLine=-1,markerLine=-1,index=0;
        for(String line:Files.readAllLines(log)){
            if(line.contains(receiptPrefix)){receipts++;if(receiptPattern.matcher(line).matches())receiptLine=index;}
            if(markerPattern.matcher(line).matches()){markers++;markerLine=index;}
            index++;
        }
        if(receipts!=1||receiptLine<0)throw new IOException("scope payload unbound: require exactly one exact path/actual SHA/count/complete ORIGINAL_EVENTS receipt");
        if(markers!=1||markerLine<=receiptLine)throw new IOException("scope outcome unproven: require unique matching post-assert GROWTH_SAMPLE strictly after receipt");
    }
    static boolean equal(long[] a,int ai,long[] b,int bi){
        for(int j=0;j<8;j++){if(a[ai]==OrderedEvents.SKY&&(j==4||j==5))continue;if(a[ai+j]!=b[bi+j])return false;}return true;
    }
    private record Query(long id,long pos,long parent,int end) {}
    private static boolean queryBegin(long kind){return kind==OrderedEvents.SEE_BEGIN||kind==OrderedEvents.BRIGHT_BEGIN;}
    private static Query evaluation(long[] data,int n,int atRow,long pulse){
        int at=atRow*8;
        long id=data[at+6];
        if(id<=0)return null;
        for(int i=atRow-1;i>=0&&data[i*8+1]==pulse;i--){
            int start=i*8;long kind=data[start];
            if(!queryBegin(kind)||data[start+6]!=id)continue;
            long pos=data[start+2],parent=data[start+7],end=kind==OrderedEvents.SEE_BEGIN?OrderedEvents.SEE_END:OrderedEvents.BRIGHT_END;
            for(int j=atRow;j<n&&data[j*8+1]==pulse;j++){
                int row=j*8;
                if(data[row]==end&&data[row+6]==id&&data[row+2]==pos&&data[row+7]==parent)return new Query(id,pos,parent,j);
                if(data[row]!=OrderedEvents.SKY||data[row+6]!=id||data[row+7]!=parent)return null;
            }
            return null;
        }
        return null;
    }
    private static int adequate(long[] data,int n,Query query,long pulse){
        for(int i=query.end()+1;i<n&&data[i*8+1]==pulse;i++){
            int at=i*8;long kind=data[at];
            if(kind==OrderedEvents.ADEQUATE)return data[at+2]==query.pos()&&data[at+6]==query.parent()?i:-1;
            if(queryBegin(kind)||kind==OrderedEvents.WRITE_HEAD||kind==OrderedEvents.SEE_END||kind==OrderedEvents.BRIGHT_END)return -1;
        }
        return -1;
    }
    private static int nextHead(long[] data,int n,int start,long pulse,long parent){
        for(int i=start;i<n&&data[i*8+1]==pulse;i++){
            int at=i*8;long kind=data[at];
            if(kind==OrderedEvents.WRITE_HEAD)return data[at+7]==parent?i:-1;
            if(queryBegin(kind)||kind==OrderedEvents.ADEQUATE||kind==OrderedEvents.SEE_END||kind==OrderedEvents.BRIGHT_END)return -1;
        }
        return -1;
    }
    public static String compare(OrderedEvents.Capture a,OrderedEvents.Capture b)throws IOException{
        for(String key:List.of("format","sample","profile","sourceCommit","classHashSetSha256","dictSchema","dictScope","dictDigest","dictComplete"))
            if(a.metadata().getProperty(key)==null||!Objects.equals(a.metadata().getProperty(key),b.metadata().getProperty(key)))throw new IOException("incomparable binding: "+key);
        long[] x=a.rows(),y=b.rows();int n=Math.min(a.count(),b.count()),i=0,writeDepth=0;
        for(;i<n;i++){if(!equal(x,i*8,y,i*8))break;if(x[i*8]==OrderedEvents.WRITE_HEAD)writeDepth++;if(x[i*8]==OrderedEvents.WRITE_RETURN)writeDepth--;}
        if(i==n)return "INCONCLUSIVE_IDENTICAL_PREFIX records="+i+" lengths="+a.count()+","+b.count();
        int at=i*8;String context=" index="+i+" pulse="+x[at+1]+" left="+Arrays.toString(Arrays.copyOfRange(x,Math.max(0,at-16),Math.min(x.length,at+32)))+" right="+Arrays.toString(Arrays.copyOfRange(y,Math.max(0,at-16),Math.min(y.length,at+32)));
        int kind=(int)x[at];
        if(x[at]!=y[at]||x[at+1]!=y[at+1]||x[at+2]!=y[at+2]||x[at+3]==y[at+3]||writeDepth!=0
            ||(kind!=OrderedEvents.SKY&&kind!=OrderedEvents.SEE_END&&kind!=OrderedEvents.BRIGHT_END))return "INCONCLUSIVE_FIRST_KIND_POSITION_REQUEST_OR_INFLIGHT_WRITE"+context;
        long pulse=x[at+1];
        Query left=evaluation(x,a.count(),i,pulse),right=evaluation(y,b.count(),i,pulse);
        if(left==null||right==null||left.id()!=right.id()||left.pos()!=right.pos()||left.parent()!=right.parent())
            return "INCONCLUSIVE_UNATTRIBUTED_SKY"+context;
        int ax=adequate(x,a.count(),left,pulse),ay=adequate(y,b.count(),right,pulse);
        if(ax<0||ay<0||x[ax*8+3]==y[ay*8+3])return "INCONCLUSIVE_NO_MATCHING_ADEQUACY_CHANGE"+context;
        int hx=nextHead(x,a.count(),ax+1,pulse,left.parent()),hy=nextHead(y,b.count(),ay+1,pulse,right.parent());
        if(hx<0||hy<0||(x[hx*8+2]==y[hy*8+2]&&x[hx*8+4]==y[hy*8+4]))return "INCONCLUSIVE_NO_NEXT_REQUEST_CHANGE"+context;
        return "MECHANISM_SUPPORT_NOT_HISTORICAL_CAUSE samePositionQueryThenAdequacyThenDifferentWriteHEAD"+context;
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=6)throw new IllegalArgumentException("TRACE1 LOG1 LOG1_SHA256 TRACE2 LOG2 LOG2_SHA256");
        try{
            var a=OrderedEvents.read(Path.of(args[0]));var b=OrderedEvents.read(Path.of(args[3]));
            completion(a,Path.of(args[0]),Path.of(args[1]),args[2]);completion(b,Path.of(args[3]),Path.of(args[4]),args[5]);
            System.out.println("LOG_BINDINGS sha256="+args[2]+","+args[5]+" outcomes=receiptThenPostAssertCorrelatedNotAuthenticatedNotNativeGateWaiver");
            System.out.println(compare(a,b));
        }catch(IOException invalid){System.out.println("INCONCLUSIVE_INVALID_OR_INCOMPLETE "+invalid.getMessage());System.exit(2);}
    }
}
