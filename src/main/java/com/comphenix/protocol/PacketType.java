// filepath: d:\Projects\Hatate-Plugin\src\main\java\com\comphenix\protocol\PacketType.java
package com.comphenix.protocol;

/**
 * Minimal stub of PacketType hierarchy used by ProtocolLib. Only constants referenced by the code exist.
 */
public final class PacketType {
    private PacketType() {}

    public static final class Play {
        private Play() {}
        public static final class Server {
            private Server() {}
            public static final Object ABILITIES = new Object();
            public static final Object CUSTOM_PAYLOAD = new Object();
        }
    }
}

