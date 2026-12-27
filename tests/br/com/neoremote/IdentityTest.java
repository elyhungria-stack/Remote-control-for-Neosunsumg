package br.com.neoremote;
import java.util.*;
public final class IdentityTest {
    static void check(boolean condition,String msg){if(!condition)throw new AssertionError(msg);}
    public static void main(String[] args){
        String mac=DeviceIdentity.macId("d8-11-22-33-44-aa");
        check(mac.equals("mac:D8:11:22:33:44:AA"),"MAC normalized");
        check(DeviceIdentity.macId("d811223344aa").equals(mac),"compact MAC");
        check(DeviceIdentity.macId("01:11:22:33:44:AA").isEmpty(),"multicast rejected");
        check(DeviceIdentity.macId("00:00:00:00:00:00").isEmpty(),"zero rejected");
        String uuid="uuid:5d123456-1234-1234-1234-123456789abc";
        check(DeviceIdentity.uuid(uuid+"::upnp:rootdevice").equals(uuid),"USN");
        check(DeviceIdentity.serviceId("_cast._tcp.","Living Room TV").isEmpty(),"name not identity");
        DeviceIdentity.Sample a=new DeviceIdentity.Sample("192.168.11.101",Arrays.asList(mac));
        DeviceIdentity.Sample b=new DeviceIdentity.Sample("192.168.11.191",Arrays.asList(mac,uuid));
        DeviceIdentity.Sample c=new DeviceIdentity.Sample(a.ip,Arrays.asList(uuid));
        check(DeviceIdentity.seen(b,Arrays.asList(a),false),"same identity after IP change");
        check(DeviceIdentity.previousAddress(b,Arrays.asList(a)).equals(a.ip),"previous address");
        check(!DeviceIdentity.seen(c,Arrays.asList(a),false),"different identifiers at same IP");
        check(DeviceIdentity.seen(c,Arrays.asList(a),true),"off check conservative");
        check(!DeviceIdentity.stableMatch(a.ids,c.ids),"not match by IP");
        check(DeviceIdentity.clean(Arrays.asList("MinhaTV")).isEmpty(),"friendly name ignored");
        System.out.println("IdentityTest OK");
    }
}
