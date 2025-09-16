// filepath: d:\Projects\Hatate-Plugin\src\main\java\com\comphenix\protocol\events\PacketContainer.java
package com.comphenix.protocol.events;

/**
 * Minimal stub of PacketContainer with write-only accessors to satisfy code usage.
 */
public class PacketContainer {
    private final Object type;

    public PacketContainer(Object type) {
        this.type = type;
    }

    public Object getType() {
        return type;
    }

    public DataWrapper<Boolean> getBooleans() {
        return new DataWrapper<>();
    }

    public DataWrapper<Float> getFloat() {
        return new DataWrapper<>();
    }

    public DataWrapper<String> getStrings() {
        return new DataWrapper<>();
    }

    public DataWrapper<byte[]> getByteArrays() {
        return new DataWrapper<>();
    }

    public static class DataWrapper<T> {
        public DataWrapper<T> write(int index, T value) {
            // no-op in stub
            return this;
        }
    }
}

