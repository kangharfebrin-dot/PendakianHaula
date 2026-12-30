// Haula 4.1 offline atlas writer. JDK 21 only. Reads non-executable public
// geodata, never user photos. Coordinates in this file are pixel EDGES.
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;
import javax.imageio.*;
import javax.imageio.stream.*;

public final class PackEarth {
    static final Path dir=Path.of("mapdata","orbit");
    static final Path installed=Path.of("app/src/main/assets/earth.bin");
    static final int budget=2470000;
    static final ArrayList<Entry> entries=new ArrayList<>();
    record Entry(int id,String name,double west,double south,double east,double north,int years,
                 int caution,BufferedImage data,byte[] bytes) {}
    static String sha(byte[] data)throws Exception{
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
    static BufferedImage image(int w,int h){return new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);}
    static void check(boolean good,String why)throws IOException{if (!good) throw new IOException(why);}
    static BufferedImage read(String filename,int x,int y,int w,int h,int step)throws Exception{
        try(var stream=ImageIO.createImageInputStream(dir.resolve(filename).toFile())){
            var reader=ImageIO.getImageReaders(stream).next();
            try {
                reader.setInput(stream,true,true);
                var spec=reader.getDefaultReadParam();
                spec.setSourceRegion(new Rectangle(x,y,w,h));
                spec.setSourceSubsampling(step,step,0,0);
                return reader.read(0,spec);
            }finally{reader.dispose();}
        }
    }
    static BufferedImage resize(BufferedImage src,int w,int h) {
        if (w==src.getWidth() && h==src.getHeight()) return src;
        while(src.getWidth()>=w*2 && src.getHeight()>=h*2)
            src=draw(src,src.getWidth()/2,src.getHeight()/2);
        return draw(src,w,h);
    }
    static BufferedImage draw(BufferedImage src,int w,int h){
        var result=image(w,h);
        var g=result.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(src,0,0,w,h,null);
        }finally{g.dispose();}
        return result;
    }
    static byte[] jpeg(BufferedImage src,float q)throws Exception{
        var bytes=new ByteArrayOutputStream();
        var w=ImageIO.getImageWritersByFormatName("jpeg").next();
        try (var stream=new MemoryCacheImageOutputStream(bytes)){
            w.setOutput(stream);
            var spec=(javax.imageio.plugins.jpeg.JPEGImageWriteParam)w.getDefaultWriteParam();
            spec.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            spec.setCompressionQuality(q);spec.setOptimizeHuffmanTables(true);
            w.write(null,new IIOImage(src,null,null),spec);
        }finally{w.dispose();}
        return bytes.toByteArray();
    }
    static void base()throws Exception{
        var world=read("world.topo.bathy.200408.3x5400x2700.jpg",0,0,5400,2700,1);
        var globe=resize(world,2048,1024);
        var global=jpeg(globe,.76f);
        entries.add(new Entry(0,"Bumi",-180,-90,180,90,0,0,null,global));
        // 92..144 E, -13..9 N. The full-resolution D1/D2 files have 240 px/degree.
        String common="world.200408.3x21600x21600.D";
        var north=read(common+"1.jpg",480,19440,12480,2160,1);
        var south=read(common+"2.jpg",480,0,12480,3120,1);
        var sea=read("world.topo.bathy.200408.3x21600x10800.jpg",16320,4860,3120,1320,1);
        int ppd=88;
        var region=image(52*ppd,22*ppd);
        var g=region.createGraphics();
        g.drawImage(resize(north,52*ppd,9*ppd),0,0,null);
        g.drawImage(resize(south,52*ppd,13*ppd),0,9*ppd,null);
        g.dispose();
        sea=resize(sea,region.getWidth(),region.getHeight());
        // Restore the BMNG shaded sea floor only below the deep ocean blue.
        // The sharper BMNG land pixels, islands and shorelines stay in place.
        for(int y=0;y<region.getHeight();y++)for(int x=0;x<region.getWidth();x++){
            int c=region.getRGB(x,y),b=c&255,r=(c>>16)&255,t=(c>>8)&255;
            // Shallow seas in the land mosaic can be nearly black (e.g.
            // Java Sea RGB 1,2,6). Require blue water in the ocean mosaic
            // as well. Never lay low resolution sea across green islands.
            if(r<14 && t<26 && ((b>=t && b>r) || t<8)){
                int d=sea.getRGB(x,y);
                int waterBlue=d&255, waterGreen=(d>>8)&255;
                if (waterBlue>waterGreen+4 && waterBlue>((d>>16)&255)+6)region.setRGB(x,y,d);
            }
        }
        int size=0;
        for(int j=0;j<2;j++)for(int i=0;i<4;i++){
            int left=92+i*13,top=9-j*11;
            var area=region.getSubimage(i*13*ppd,j*11*ppd,13*ppd,11*ppd);
            var bytes=jpeg(area,.65f);
            entries.add(new Entry(-1-j*4-i,"Indonesia",left,top-11,left+13,top,0,0,null,bytes));
            size+=bytes.length;
        }
        System.out.println("Globe "+global.length+" Indonesia "+size);
    }
    static String extract(String json,String field){
        var m=Pattern.compile("\""+field+"\":(?:\")?([^\",}]+)").matcher(json);
        if(!m.find()) throw new IllegalArgumentException("Missing "+field);
        return m.group(1);
    }
    static int peaks(boolean trial)throws Exception {
        int n=0;
        var locations=Files.readAllLines(Path.of("scripts/detail.tsv"));
        for(int id=1;id<=53;id++){
            var meta=dir.resolve(id+".json");
            if(!Files.exists(meta) && trial)continue;
            var desc=Files.readString(meta);
            var vals=locations.get(id-1).split("\t");
            double lat=Double.parseDouble(vals[0]),lon=Double.parseDouble(vals[1]);
            check(Integer.parseInt(extract(desc,"id"))==id && Double.parseDouble(extract(desc,"lat"))==lat &&
                    Double.parseDouble(extract(desc,"lon"))==lon && vals[2].equals(extract(desc,"name")),"Peak metadata");
            int years=0;
            for(int t=2023;t<=2025;t++)if(desc.contains("/"+t+"/"))years|=1<<(t-2023);
            double gap=Double.parseDouble(extract(desc,"gap"));
            int blank=Integer.parseInt(extract(desc,"blank"));
            check(years!=0,"No provenance");
            if(gap>12 || blank>0){
                System.out.println("Skipped "+id+" "+vals[2]+" gap="+gap+" blank="+blank);
                continue;
            }
            byte[] rgb=Files.readAllBytes(dir.resolve(id+".rgb"));
            check(rgb.length==576*576*3 && sha(rgb).equals(extract(desc,"sha")),"TCI checksum");
            var pic=image(576,576);
            for(int y=0,k=0;y<576;y++)for(int x=0;x<576;x++,k+=3)
                pic.setRGB(x,y,((rgb[k]&255)<<16)|((rgb[k+1]&255)<<8)|(rgb[k+2]&255));
            double h=Double.parseDouble(extract(desc,"sizeM"))/2/6371000*180/Math.PI,w=h/Math.cos(lat*Math.PI/180);
            entries.add(new Entry(id,vals[2],lon-w,lat-h,lon+w,lat+h,years,(int)Math.round(gap*100),pic,null));
            n++;
        }
        return n;
    }
    static byte[] pack(int side,float q)throws Exception {
        var data=new ByteArrayOutputStream();
        var blocks=new ArrayList<byte[]>();
        try(var out=new DataOutputStream(data)){
            out.writeInt(0x48454131);
            out.writeInt(entries.size());
            for(Entry e:entries){
                byte[] payload=e.bytes!=null ? e.bytes : jpeg(resize(e.data,side,side),q);
                out.writeInt(e.id);out.writeUTF(e.name);
                out.writeDouble(e.west);out.writeDouble(e.south);out.writeDouble(e.east);out.writeDouble(e.north);
                out.writeInt(e.years);out.writeInt(e.caution);out.writeInt(payload.length);
                blocks.add(payload);
            }
            for(byte[] b:blocks)out.write(b);
        }
        return data.toByteArray();
    }
    public static void main(String[] args)throws Exception {
        boolean trial=Arrays.asList(args).contains("--trial");
        boolean verify=Arrays.asList(args).contains("--verify");
        check(!verify||!trial,"--verify requires full sources");
        ImageIO.setUseCache(false);
        for(var line:Files.readAllLines(Path.of("scripts/earth-sources.sha256"))){
            var pair=line.split("  ");
            if(!line.isBlank())check(sha(Files.readAllBytes(dir.resolve(pair[1]))).equals(pair[0]),pair[1]);
        }
        base();
        int n=peaks(trial);
        check(n>0,"No usable summit images");
        int side=576;float q=.66f;
        byte[] b=pack(side,q);
        while (b.length>budget && side>=448){
            System.out.println("Candidate "+side+" Q "+q+" size "+b.length);
            if (q<=.501f){ side-=32; q=.66f; }
            else q=Math.round((q-.02f)*100)/100f;
            b=pack(side,q);
        }
        check(b.length<=budget && (trial || (n==53 && side==576)),"Inadequate coverage or size");
        System.out.println("Selected "+side+" px, Q "+q+", "+b.length+" bytes, "+sha(b));
        var target=trial?dir.resolve("trial.bin"):installed;
        if(!trial) {
            var expected=Files.readAllLines(Path.of("scripts/trail.sha256")).stream()
                    .filter(s->s.endsWith("  earth.bin")).findFirst();
            check(expected.isPresent() && expected.get().startsWith(sha(b)+"  "),"Unreviewed atlas");
        }
        if(verify) {
            check(Arrays.equals(b,Files.readAllBytes(installed)),"Atlas differs from local source");
            System.out.println("Verified "+entries.size()+" packaged textures");
            return;
        }
        var tmp=target.resolveSibling(target.getFileName()+".tmp");
        Files.write(tmp,b);
        Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
    }
}
