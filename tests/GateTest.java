package io.github.krotname.splittimezone;

import java.util.Arrays;

public class GateTest {
    public static void main(String[] args) throws Exception {
        assert WirelessRules.LOOPBACK.equals("127.0.0.1");
        assert WirelessRules.port("1024")==1024 && WirelessRules.port("65535")==65535;
        for(String bad:Arrays.asList("0","1023","65536","-1024","abcd","1234 ","01024","1:2000","1234\n")){
            try { WirelessRules.port(bad); throw new AssertionError("bad port"); }
            catch(IllegalArgumentException expected){}
        }
        assert WirelessRules.code("000012");
        assert !WirelessRules.code("12345") && !WirelessRules.code("1234567") && !WirelessRules.code(" 12345");
        String addr="192.0.2.1";
        String neighbor=addr+" dev wlan0 lladdr 02:00:00:00:11:22 STALE";
        String saved=WirelessRules.fingerprint(addr,neighbor);
        assert saved.equals(addr+" 02:00:00:00:11:22");
        assert WirelessRules.matches(saved,WirelessRules.fingerprint(addr,neighbor.replace("STALE","REACHABLE")));
        assert !WirelessRules.matches(saved,WirelessRules.fingerprint(addr,neighbor.replace("11:22","11:33")));
        assert !WirelessRules.matches("","");
        assert WirelessRules.fingerprint("192.0.2.2",neighbor).isEmpty();
        assert WirelessRules.fingerprint(addr,neighbor.replace("wlan0","rmnet0")).isEmpty();
        assert WirelessRules.fingerprint(addr,neighbor.replace("STALE","FAILED")).isEmpty();
        Gate gate = new Gate();
        assert gate.takeNetworkEvent();
        assert !gate.active();
        gate.activity("12345 procstate TOP  seq 1", 12345);
        assert !gate.active();
        long away = gate.generation();
        Thread idle = new Thread(() -> {
            try { gate.await(away, 1); }
            catch (InterruptedException e) { throw new AssertionError(e); }
        });
        idle.start();
        Thread.sleep(150);
        assert idle.getState() == Thread.State.WAITING;
        gate.networkEvent();
        idle.join(1000);
        assert !idle.isAlive() && gate.takeNetworkEvent();
        assert gate.generation()!=away;
        Gate changed=new Gate();
        changed.takeNetworkEvent();
        changed.home(true);
        changed.foreground(true);
        long initial=changed.generation();
        changed.networkEvent();
        assert !changed.active() && changed.generation()!=initial;
        assert changed.takeNetworkEvent() && changed.active();
        gate.home(true);
        assert gate.active();
        gate.activity("123456 procstate LAST seq 2",12345);
        assert gate.active();
        gate.activity("12345 procstate TOPS seq 3",12345);
        assert !gate.active();
        gate.activity("12345 procstate TOP seq 4",12345);
        assert gate.active();
        gate.activity("12345 procstate LAST seq 5",12345);
        assert !gate.active();
        gate.home(false);
        gate.home(true);
        assert !gate.active();
        gate.activity("12345 procstate TOP seq 6",12345);
        gate.activity("12345 gone",12345);
        assert !gate.active();
        // Wi-Fi can disappear and return while the same Chrome window stays on top.
        gate.foreground(true);
        long before = gate.generation();
        gate.home(false);
        assert !gate.active() && gate.generation()!=before;
        gate.home(true);
        assert gate.active() && gate.generation()==before+2;
        gate.foreground(false);
        gate.home(false);
        gate.home(true);
        assert !gate.active();
        assert Domains.parse("Example.ORG\nexample.org,cdn.example.com")
                .equals(Arrays.asList("example.org","cdn.example.com"));
        for (String bad : new String[]{"", "a", "..com", "a.com;id","local.lan","1.2.3.4","https://x.org/path"}) {
            try { Domains.parse(bad); throw new AssertionError(bad); }
            catch (IllegalArgumentException expected) {}
        }
        // UiState: domain validation, pluralization, age formatting, status codes and snapshots.
        UiState.DomainStats emptyStats = UiState.inspectDomains("   \n  ", true);
        assert emptyStats.empty && !emptyStats.valid && emptyStats.count == 0;
        UiState.DomainStats okStats = UiState.inspectDomains("Example.ORG\nsub.example.net\nexample.org", true);
        assert okStats.valid && !okStats.empty && okStats.count == 2 && okStats.message.equals("2 домена");
        UiState.DomainStats badStats = UiState.inspectDomains("https://example.org/path", false);
        assert !badStats.valid && !badStats.empty && badStats.message.contains("hostnames");
        assert UiState.pluralDomains(0, true).equals("0 доменов");
        assert UiState.pluralDomains(1, true).equals("1 домен");
        assert UiState.pluralDomains(2, true).equals("2 домена");
        assert UiState.pluralDomains(5, true).equals("5 доменов");
        assert UiState.pluralDomains(11, true).equals("11 доменов");
        assert UiState.pluralDomains(21, true).equals("21 домен");
        assert UiState.pluralDomains(1, false).equals("1 domain") && UiState.pluralDomains(3, false).equals("3 domains");
        assert UiState.pluralTabs(1, true).equals("1 вкладка") && UiState.pluralTabs(4, true).equals("4 вкладки") && UiState.pluralTabs(12, true).equals("12 вкладок");
        assert UiState.formatAge(0, true).equals("только что") && UiState.formatAge(15, true).equals("15 с назад");
        assert UiState.formatAge(125, false).equals("2 m ago") && UiState.formatAge(7300, false).equals("2 h ago");
        assert UiState.isValidTimeZone("Europe/Moscow") && UiState.isValidTimeZone("America/New_York");
        assert !UiState.isValidTimeZone("") && !UiState.isValidTimeZone("Mars/Olympus");
        // Disabled in root mode must sync rootActive -> false so mode switch never stays stuck.
        UiState.ViewModel rootOff = UiState.fromCode("disabled", true, true, "Europe/Moscow");
        assert rootOff.tone == UiState.Tone.OFF && !rootOff.running && Boolean.FALSE.equals(rootOff.rootActiveSync);
        UiState.ViewModel pairErr = UiState.fromCode("pair-error ConnectException", false, false, "UTC");
        assert pairErr.tone == UiState.Tone.ATTENTION && pairErr.fix == UiState.Fix.PAIR && pairErr.detailBody.contains("ConnectException");
        UiState.ViewModel portErr = UiState.fromCode("port SocketTimeout", false, true, "UTC");
        assert portErr.tone == UiState.Tone.ATTENTION && portErr.fix == UiState.Fix.SERVICE && portErr.detailBody.contains("SocketTimeout");
        UiState.ViewModel rootDenied = UiState.fromCode("root-unavailable", true, true, "Europe/Moscow");
        assert rootDenied.tone == UiState.Tone.ATTENTION && rootDenied.fix == UiState.Fix.SERVICE && rootDenied.rootActiveSync == null;
        UiState.ViewModel snapRun = UiState.fromSnapshot(
                new UiState.Snapshot("running", "America/New_York", 2, 14, 3, 0, 4, 12, "assigned", 2, 0, ""),
                true, true, "Europe/Moscow");
        assert snapRun.tone == UiState.Tone.ACTIVE && snapRun.running && Boolean.TRUE.equals(snapRun.rootActiveSync);
        assert snapRun.activeZone.equals("America/New_York") && snapRun.headline.contains("2 вкладки");
        UiState.ViewModel snapIdle = UiState.fromSnapshot(
                new UiState.Snapshot("idle-chrome", "", 0, 5, 1, 0, -1, -1, "", 0, 0, ""),
                false, false, "UTC");
        assert snapIdle.tone == UiState.Tone.IDLE_HOME && snapIdle.running && snapIdle.activeZone.isEmpty();
        UiState.ViewModel snapBadTz = UiState.fromSnapshot(
                new UiState.Snapshot("running", "Invalid/Zone", 1, 1, 1, 1, 10, 10, "retry", 0, 1, "connect-http500"),
                false, false, "UTC");
        assert snapBadTz.activeZone.isEmpty() && snapBadTz.detailBody.contains("connect-http500");
        // Stress-check 2000 rapid state evaluations for allocation/regex stability.
        for (int i = 0; i < 2000; i++) {
            UiState.ViewModel vm = UiState.fromSnapshot(
                    new UiState.Snapshot(i % 2 == 0 ? "running" : "idle-chrome", "America/Chicago", i % 7, i, i / 10, 0, i % 120, i % 90, "assigned", i % 7, 0, ""),
                    i % 3 == 0, i % 2 == 0, "Europe/Moscow");
            assert vm.tone != null && !vm.headline.isEmpty();
        }
        System.out.println("PASS: home, away, foreground, sleep, background, exit, UI state and input validation");
    }
}
