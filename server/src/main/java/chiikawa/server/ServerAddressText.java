package chiikawa.server;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** 시작 시 수집한 장치 목록을 접속 안내로 바꾼다. 장치 조회나 네트워크 접속은 하지 않는다. */
final class ServerAddressText {
    record Device(String name, String displayName, boolean up, boolean loopback,
                  boolean virtual, List<InetAddress> addresses) {
        Device { addresses = List.copyOf(addresses); }
    }

    private record Candidate(Device device, String address, boolean virtual) {}

    private static final List<String> VIRTUAL_NAMES = List.of(
            "virtual", "vbox", "vmware", "hyper-v", "vethernet", "wsl", "docker", "vpn", "tun", "tap");

    private ServerAddressText() {}

    static List<String> lines(List<Device> devices, int port, boolean lookupFailed) {
        var candidates = new ArrayList<Candidate>();
        for (Device device : devices) {
            if (!device.up() || device.loopback()) { continue; }
            device.addresses().stream()
                    .filter(address -> address instanceof Inet4Address && !address.isLoopbackAddress())
                    .map(InetAddress::getHostAddress).distinct()
                    .forEach(address -> candidates.add(new Candidate(device, address, looksVirtual(device))));
        }
        candidates.sort(Comparator.comparing(Candidate::virtual)
                .thenComparing(candidate -> candidate.device().name())
                .thenComparing(Candidate::address));

        var lines = new ArrayList<String>();
        lines.add("이 컴퓨터에서 접속: localhost:" + port);
        if (lookupFailed) { lines.add("네트워크 장치 정보를 조회하지 못했습니다."); }
        if (candidates.isEmpty()) {
            lines.add("다른 컴퓨터에서 접속할 IPv4 주소 후보가 없습니다. 네트워크 연결을 확인하세요.");
        } else {
            lines.add("같은 네트워크의 다른 컴퓨터에서 접속할 주소 후보:");
            for (Candidate candidate : candidates) {
                Device device = candidate.device();
                String label = device.name();
                if (device.displayName() != null && !device.displayName().isBlank()
                        && !device.displayName().equals(device.name())) {
                    label += " / " + device.displayName();
                }
                lines.add("  " + candidate.address() + ":" + port + " (" + label + ")"
                        + (candidate.virtual() ? " [가상 장치 추정]" : ""));
            }
        }
        lines.add("같은 와이파이/네트워크에 연결해야 합니다. 가상 장치 표시는 이름 등에 따른 추측입니다.");
        lines.add("첫 실행 때 Windows 방화벽 허용 창이 뜰 수 있습니다. 같은 네트워크에서 접속하려면 허용하세요.");
        return List.copyOf(lines);
    }

    private static boolean looksVirtual(Device device) {
        String names = (device.name() + " " + device.displayName()).toLowerCase(Locale.ROOT);
        return device.virtual() || VIRTUAL_NAMES.stream().anyMatch(names::contains);
    }
}
