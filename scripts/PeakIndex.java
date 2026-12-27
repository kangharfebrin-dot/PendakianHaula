import org.mapsforge.map.reader.MapFile;
import org.mapsforge.core.model.Tile;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

class PeakIndex {
    public static void main(String[] args) throws Exception {
        var map = new MapFile(args[0],"id");
        var header = map.getMapFileHeader();
        int z = header.getMapFileInfo().zoomLevelMax;
        var sub = header.getSubFileParameter(z);
        int scale = 1 << (z-sub.baseZoomLevel);
        Set<String> entries = new TreeSet<>();
        Set<String> spots = new TreeSet<>();
        for (long y=sub.boundaryTileTop; y<=sub.boundaryTileBottom; y++) {
            for (long x=sub.boundaryTileLeft;x<=sub.boundaryTileRight;x+=12) {
                Tile tl=new Tile((int)x*scale,(int)y*scale,(byte)z,256);
                Tile br=new Tile((int)Math.min(x+12,sub.boundaryTileRight+1)*scale-1,((int)y+1)*scale-1,(byte)z,256);
                var result = map.readPoiData(tl,br);
                if (result==null) continue;
                for (var poi:result.pois) {
                    String name="", height="";
                    boolean summit=false;
                    String type="";
                    for (var tag:poi.tags) {
                        if (tag.key.equals("natural") && (tag.value.equals("peak") || tag.value.equals("volcano"))) summit=true;
                        if (tag.key.equals("tourism") && tag.value.equals("camp_site")) type="Kemah";
                        if (tag.key.equals("tourism") && tag.value.equals("alpine_hut")) type="Shelter";
                        if (tag.key.equals("amenity") && tag.value.equals("shelter")) type="Shelter";
                        if (tag.key.equals("natural") && tag.value.equals("spring")) type="Sumber air";
                        if (tag.key.equals("amenity") && tag.value.equals("drinking_water")) type="Sumber air";
                        if (tag.key.equals("name")) name=tag.value.replaceAll("\\s+"," ").trim();
                        if (tag.key.equals("ele")) height=tag.value;
                    }
                    if (!summit && !name.isEmpty()) {
                        String lower=name.toLowerCase(Locale.ROOT);
                        if(((lower.contains("basecamp")||lower.contains("base camp"))&&!lower.matches(".*(band|dunia|racing|club|gaming|futsal|badminton|bengkel|komunitas|office|stadion|kantor).*"))||lower.contains("pos pendakian")
                            ||lower.contains("pos registrasi"))type="Basecamp";
                        else if(lower.matches("pos\\s*([0-9]+|[ivx]+)\\b.*") || lower.contains("pos pendaki"))type="Pos";
                    }
                    if (!type.isEmpty() && !summit) {
                        spots.add(String.format(Locale.US,"%s\t%.6f\t%.6f\t%s",type,poi.position.latitude,poi.position.longitude,name.isEmpty()?type:name));
                    }
                    if (summit && !name.isEmpty()) {
                        entries.add(String.format(Locale.US,"%s\t%.6f\t%.6f\t%s",name,poi.position.latitude,poi.position.longitude,height));
                    }
                }
            }
        }
        System.out.println("Map: "+map.boundingBox()+" zoom "+z+" peaks "+entries.size());
        Files.write(Paths.get(args[1]),entries,StandardCharsets.UTF_8);
        if(args.length>2){
            Files.write(Paths.get(args[2]),spots,StandardCharsets.UTF_8);
            System.out.println("Outdoor POIs: "+spots.size());
        }
        map.close();
    }
}
