import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/**
 * Offline resource build for Haula's nine short mono 22.05 kHz, 16-bit PCM cues.
 * RFC 9639, fixed blocking, fixed prediction and a single Rice partition.
 * No media tools or network. The Android player reads ordinary FLAC resources.
 */
public class PackVoice {
    static final int BLOCK=1024;
    static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException("Unexpected or corrupted Haula cue");
    }
    static int crc(byte[] src,int begin,int end,int size,int poly) {
        int value=0;
        for(int i=begin;i<end;i++){
            value^=(src[i]&255)<<(size-8);
            for(int j=0;j<8;j++) value=(value<<1)^((value&(1<<(size-1)))!=0 ? poly:0);
        }
        return value&((1<<size)-1);
    }
    static class Bits extends ByteArrayOutputStream {
        int n,partial;
        void put(int x,int count) {
            for(int i=count-1;i>=0;i--){
                partial=partial*2+((x>>>i)&1);
                if (++n==8) { write(partial);partial=0;n=0; }
            }
        }
        void align(){ if(n!=0) put(0,8-n); }
        void checksum(int size,int poly) { put(crc(buf,0,count,size,poly),size); }
    }
    static class Read {
        final byte[] data;
        int bit=0;
        Read(byte[] data) {this.data=data;}
        int take(int n) {
            int value=0;
            while (n-->0) { value=(value<<1)|((data[bit>>>3]>>>(7-(bit&7)))&1);bit++; }
            return value;
        }
    }
    static byte[] frame(int frame,short[] samples) throws IOException {
        int count=samples.length;
        int[] differences=new int[count];
        for(int i=0;i<count;i++) differences[i]=samples[i];
        long best=16L*count;
        int order=-1,k=0;
        int[] residual=new int[count];
        for(int d=0;d<=Math.min(4,count-1);d++) {
            int[] codes=new int[count];
            for(int i=d;i<count;i++) codes[i]=(differences[i]<<1)^(differences[i]>>31);
            for(int j=0;j<=14;j++) {
                long size=16L*d+10L+(count-d)*(j+1L);
                for(int i=d;i<count && size<best;i++) size+=codes[i]>>>j;
                if (size<best) { best=size; k=j; order=d; residual=codes; }
            }
            for(int i=count-1;i>d;i--) differences[i]-=differences[i-1];
        }
        Bits out=new Bits();
        out.put(0xfff87608,32); // 16-bit sample count follows frame number
        out.put(frame,8);
        out.put(count-1,16);
        out.checksum(8,7);
        if (order<0) {
            out.put(2,8);
            for(short s:samples) out.put(s,16);
        } else {
            out.put((8+order)*2,8);
            for(int i=0;i<order;i++) out.put(samples[i],16);
            out.put(k,10);
            for(int i=order;i<count;i++) {
                out.put(0,residual[i]>>>k);
                out.put(1,1);
                out.put(residual[i],k);
            }
        }
        out.align();
        out.checksum(16,0x8005);
        return out.toByteArray();
    }

    static byte[] encode(byte[] wav) throws Exception {
        ByteBuffer pcm=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        require(pcm.getInt(16)==16 && pcm.getShort(20)==1 && pcm.getShort(22)==1 &&
            pcm.getInt(24)==22050 && pcm.getShort(34)==16 && pcm.getInt(40)==wav.length-44);
        int total=(wav.length-44)/2;
        require(total>BLOCK && total<128*BLOCK);
        ByteArrayOutputStream file=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(file);
        out.writeBytes("fLaC");
        out.writeInt(0x80000022);
        out.writeShort(BLOCK);
        out.writeShort(BLOCK);
        out.write(new byte[6]);
        out.writeLong((22050L<<44)|(15L<<36)|total);
        // STREAMINFO defines this field as the MD5 of unencoded samples.
        out.write(MessageDigest.getInstance("MD5").digest(Arrays.copyOfRange(wav,44,wav.length)));
        pcm.position(44);
        for(int i=0;i<total;i+=BLOCK) {
            short[] block=new short[Math.min(BLOCK,total-i)];
            for (int j=0;j<block.length;j++) block[j]=pcm.getShort();
            out.write(frame(i/BLOCK,block));
        }
        return file.toByteArray();
    }

    static void verify(byte[] wav,byte[] flac) throws Exception {
        Read r=new Read(flac);
        require(r.take(32)==0x664c6143 && r.take(32)==0x80000022);
        require(r.take(16)==BLOCK && r.take(16)==BLOCK);
        r.take(24);r.take(24);
        require(r.take(20)==22050 && r.take(3)==0 && r.take(5)==15 && r.take(4)==0);
        int total=r.take(32);
        require(2*total==wav.length-44);
        byte[] hash=MessageDigest.getInstance("MD5").digest(Arrays.copyOfRange(wav,44,wav.length));
        for(byte b:hash) require(r.take(8)==(b&255));
        ByteBuffer original=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        int[][] weights={{},{1},{2,-1},{3,-3,1},{4,-6,4,-1}};
        for(int start=0;start<total;start+=BLOCK) {
            int offset=r.bit/8;
            require(r.take(16)==0xfff8 && r.take(4)==7 && r.take(4)==6 && r.take(8)==8);
            require(r.take(8)==start/BLOCK);
            int n=r.take(16)+1;
            require(n==Math.min(BLOCK,total-start));
            require(crc(flac,offset,r.bit/8,8,7)==r.take(8));
            int type=r.take(8);
            require(type==2 || type>=16 && type<=24 && (type&1)==0);
            int d=type==2 ? n : type/2-8;
            int[] samples=new int[n];
            for(int i=0;i<d;i++) samples[i]=(short)r.take(16);
            if (type!=2) {
                require(r.take(6)==0);
                int k=r.take(4);
                require(k<15);
                for(int i=d;i<n;i++) {
                    int q=0;
                    while(r.take(1)==0) q++;
                    int value=(q<<k)+r.take(k);
                    int sample=(value>>>1)^-(value&1);
                    for(int j=0;j<d;j++) sample+=weights[d][j]*samples[i-j-1];
                    samples[i]=sample;
                }
            }
            for(int i=0;i<n;i++) require(samples[i]==original.getShort(44+2*(start+i)));
            while ((r.bit&7)!=0) require(r.take(1)==0);
            require(crc(flac,offset,r.bit/8,16,0x8005)==r.take(16));
        }
        require(r.bit==flac.length*8);
    }

    public static void main(String[] args) throws Exception {
        Path raw=Paths.get(args[0]),target=Paths.get(args[1]);
        boolean compare=args.length==3;
        if (!compare) Files.createDirectories(target);
        int before=0,after=0,count=0;
        try (ZipFile zip=compare?new ZipFile(args[2]):null; var inputs=Files.newDirectoryStream(raw,"alert_*.wav")) {
            Map<String,byte[]> entries=new HashMap<>();
            if (compare) {
                for(var entry:Collections.list(zip.entries())) if(entry.getName().endsWith(".flac")) {
                    require(entry.getMethod()==ZipEntry.STORED);
                    byte[] bytes=zip.getInputStream(entry).readAllBytes();
                    entries.put(Base64.getEncoder().encodeToString(Arrays.copyOfRange(bytes,26,42)),bytes);
                }
                require(entries.size()==9);
            }
            for (Path input:inputs) {
                byte[] wav=Files.readAllBytes(input);
                byte[] data=encode(wav);
                verify(wav,data);
                String key=Base64.getEncoder().encodeToString(Arrays.copyOfRange(data,26,42));
                Path output=target.resolve(input.getFileName().toString().replace(".wav",".flac"));
                if (!compare) Files.write(output,data);
                else {
                    byte[] resource=entries.remove(key);
                    require(Arrays.equals(data,resource) && Arrays.equals(data,Files.readAllBytes(output)));
                    verify(wav,resource);
                }
                count++;
                before+=wav.length;
                after+=data.length;
            }
            require(entries.isEmpty() && count==9);
        }
        System.out.println(count+" cues, all "+((before-44*count)/2)+" PCM samples identical. "+before+" -> "+after+" bytes.");
    }
}
