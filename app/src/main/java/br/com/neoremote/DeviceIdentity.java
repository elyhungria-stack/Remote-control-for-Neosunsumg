package br.com.neoremote;
import java.util.*;
import java.util.regex.*;
/** Identifiers advertised by a local device, not inferred from an IP. */
final class DeviceIdentity {
    static String mac(String raw){
        if(raw==null)return "";String value=raw.trim().replace("-",":").toUpperCase(Locale.ROOT);
        if(value.matches("[0-9A-F]{12}"))value=String.join(":",value.substring(0,2),value.substring(2,4),value.substring(4,6),value.substring(6,8),value.substring(8,10),value.substring(10,12));
        if(!value.matches("([0-9A-F]{2}:){5}[0-9A-F]{2}")||value.equals("00:00:00:00:00:00")||value.equals("FF:FF:FF:FF:FF:FF"))return "";
        if((Integer.parseInt(value.substring(0,2),16)&1)!=0)return "";
        return value;
    }
    static String macId(String raw){String m=mac(raw);return m.isEmpty()?"":"mac:"+m;}
    static String uuid(String raw){
        if(raw==null)return "";Matcher m=Pattern.compile("(?i)(?:uuid:)?([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})(?:::.*)?").matcher(raw.trim());
        if(!m.matches()||m.group(1).equals("00000000-0000-0000-0000-000000000000"))return "";
        return "uuid:"+m.group(1).toLowerCase(Locale.ROOT);
    }
    static String serviceId(String type,String raw){
        if(raw==null||type==null)return "";String u=uuid(raw);if(!u.isEmpty())return u;
        String s=raw.trim();if(!s.matches("[A-Za-z0-9_-]{12,80}")||s.matches("0+")||s.equalsIgnoreCase("unknown"))return "";
        return "service:"+type.toLowerCase(Locale.ROOT)+":"+s.toLowerCase(Locale.ROOT);
    }
    static Set<String> clean(Collection<String> data){
        Set<String> out=new LinkedHashSet<>();if(data!=null)for(String s:data)if(s!=null&&!s.isEmpty()&&s.length()<=150&&out.size()<12&&s.matches("(mac:|uuid:|service:)[A-Za-z0-9_.:-]+"))out.add(s);return out;
    }
    static boolean stableMatch(Collection<String> left,Collection<String> right){
        if(left==null||right==null)return false;for(String s:left)if(!s.isEmpty()&&right.contains(s))return true;return false;
    }
    static final class Sample {
        final String ip;final Set<String> ids;
        Sample(String i,Collection<String> k){ip=i;ids=clean(k);}
        boolean sameIdentity(Sample other){return stableMatch(ids,other.ids);}
        boolean sameAddress(Sample other){return ip.equals(other.ip);}
    }
    static boolean seen(Sample target,List<Sample> observations,boolean conservative){
        if(observations==null)return false;
        for(Sample s:observations)if(target.sameIdentity(s)||target.sameAddress(s)&&(conservative||target.ids.isEmpty()||s.ids.isEmpty()))return true;
        return false;
    }
    static String previousAddress(Sample target,List<Sample> observed){
        if(observed!=null)for(Sample s:observed)if(!target.ip.equals(s.ip)&&target.sameIdentity(s))return s.ip;return "";
    }
    static String display(Collection<String> ids){
        List<String> result=new ArrayList<>();List<String> sorted=new ArrayList<>(ids);sorted.sort(Comparator.comparingInt(id->id.startsWith("mac:")?0:id.startsWith("uuid:")?1:2));for(String id:sorted){
            if(id.startsWith("mac:"))result.add("MAC anunciado: "+id.substring(4));
            else if(id.startsWith("uuid:"))result.add("UUID: "+id.substring(5));
            else if(id.startsWith("service:"))result.add("ID de serviço: "+id.substring(id.lastIndexOf(':')+1));
            if(result.size()>=2)break;
        }
        return String.join("\n",result);
    }
}
