package chiikawa.server;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class ServerAddressTextTest {
    private ServerAddressText.Device device(String name, boolean up, boolean loopback,
                                             boolean virtual, String... addresses) throws Exception {
        var values = new ArrayList<InetAddress>();
        for (String address : addresses) { values.add(InetAddress.getByName(address)); }
        return new ServerAddressText.Device(name, name, up, loopback, virtual, values);
    }

    @Test void excludesDownLoopbackAndIpv6ButKeepsAllOtherIpv4() throws Exception {
        String text = String.join("\n", ServerAddressText.lines(List.of(
                device("down", false, false, false, "10.0.0.2"),
                device("loop", true, true, false, "10.0.0.3"),
                device("wifi", true, false, false, "127.0.0.2", "::1", "fe80::1",
                        "192.168.1.10", "192.168.1.11", "192.168.1.10")), 6000, false));
        assertTrue(text.contains("192.168.1.10:6000 (wifi)"));
        assertTrue(text.contains("192.168.1.11:6000 (wifi)"));
        assertEquals(1, text.split("192.168.1.10", -1).length - 1);
        assertFalse(text.contains("10.0.0.2"));
        assertFalse(text.contains("10.0.0.3"));
        assertFalse(text.contains("127.0.0.2"));
        assertFalse(text.contains("fe80"));
        assertFalse(text.contains("::1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"VirtualBox", "vboxnet", "VMware", "Hyper-V", "vEthernet",
            "WSL", "Docker", "VPN", "tun0", "tap0"})
    void virtualNamesFollowPhysicalAndAreMarked(String name) throws Exception {
        var lines = ServerAddressText.lines(List.of(device(name, true, false, false, "10.0.0.1"),
                device("wifi", true, false, false, "192.168.1.2")), 5000, false);
        assertTrue(lines.get(2).contains("192.168.1.2:5000"));
        assertTrue(lines.get(3).contains("[가상 장치 추정]"));
    }

    @Test void virtualFlagAndDisplayNameAlsoMarkCandidates() throws Exception {
        var devices = List.of(device("a", true, false, true, "10.0.0.1"),
                new ServerAddressText.Device("b", "WSL adapter", true, false, false,
                        List.of(InetAddress.getByName("10.0.0.2"))));
        assertEquals(2, ServerAddressText.lines(devices, 5000, false).stream()
                .filter(line -> line.contains("[가상 장치 추정]")).count());
    }

    @Test void sortsByDeviceThenAddressWithoutMutatingInput() throws Exception {
        var devices = new ArrayList<>(List.of(device("z", true, false, false, "10.0.0.1"),
                device("a", true, false, false, "10.0.0.3", "10.0.0.2")));
        var lines = ServerAddressText.lines(devices, 5000, false);
        assertTrue(lines.get(2).contains("10.0.0.2"));
        assertTrue(lines.get(3).contains("10.0.0.3"));
        assertTrue(lines.get(4).contains("10.0.0.1"));
        assertEquals("z", devices.getFirst().name());
    }

    @Test void emptyCandidatesKeepLocalhostPortAndNetworkAndFirewallAdvice() {
        String text = String.join("\n", ServerAddressText.lines(List.of(), 6123, false));
        assertTrue(text.contains("localhost:6123"));
        assertTrue(text.contains("IPv4 주소 후보가 없습니다"));
        assertTrue(text.contains("같은 와이파이/네트워크"));
        assertTrue(text.contains("Windows 방화벽 허용 창"));
        assertFalse(text.contains("조회하지 못했습니다"));
    }

    @Test void lookupFailureIsDistinctAndStillProvidesFallback() {
        String text = String.join("\n", ServerAddressText.lines(List.of(), 5000, true));
        assertTrue(text.contains("조회하지 못했습니다"));
        assertTrue(text.contains("후보가 없습니다"));
        assertTrue(text.contains("localhost:5000"));
    }

    @Test void snapshotCopiesAddressesAndMissingDisplayNameUsesDeviceName() throws Exception {
        var addresses = new ArrayList<>(List.of(InetAddress.getByName("10.0.0.1")));
        var device = new ServerAddressText.Device("wifi", null, true, false, false, addresses);
        addresses.clear();
        assertTrue(ServerAddressText.lines(List.of(device), 5000, false).get(2).contains("(wifi)"));
        assertThrows(UnsupportedOperationException.class, () -> device.addresses().clear());
    }
}
