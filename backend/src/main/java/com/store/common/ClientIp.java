package com.store.common;

import jakarta.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.util.Arrays;
import java.util.HexFormat;

/** The visitor's address. nginx always overwrites X-Real-IP, so clients that come through it cannot fake it. */
public final class ClientIp {

    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        String real = request.getHeader("X-Real-IP");
        // 45 = the longest textual IPv6 address
        return real == null || real.isBlank() || real.length() > 45 ? request.getRemoteAddr() : real.trim();
    }

    /** One visitor for counting: an IPv6 connection owns a whole /64, so its last 64 bits are left out. */
    public static String network(String ip) {
        if (ip.indexOf(':') < 0) {
            return ip;
        }
        try {
            byte[] address = Inet6Address.ofLiteral(ip).getAddress();
            return address.length == 16 ? HexFormat.of().formatHex(Arrays.copyOf(address, 8)) + "/64" : ip;
        } catch (IllegalArgumentException e) {
            return ip;
        }
    }
}
