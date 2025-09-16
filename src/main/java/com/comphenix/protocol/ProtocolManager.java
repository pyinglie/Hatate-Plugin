// filepath: d:\Projects\Hatate-Plugin\src\main\java\com\comphenix\protocol\ProtocolManager.java
package com.comphenix.protocol;

import com.comphenix.protocol.events.PacketContainer;
import org.bukkit.entity.Player;

/**
 * Minimal stub ProtocolManager. All methods are no-ops to satisfy compilation.
 */
public class ProtocolManager {
    public PacketContainer createPacket(Object type) {
        return new PacketContainer(type);
    }

    public void sendServerPacket(Player player, PacketContainer packet) {
        // no-op
    }
}

