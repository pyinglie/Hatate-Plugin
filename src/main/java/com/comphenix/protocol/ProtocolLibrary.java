package com.comphenix.protocol;

/**
 * Minimal stub of ProtocolLibrary to allow compilation without the real ProtocolLib.
 * All operations are no-op and only exist to satisfy references in the codebase.
 */
public final class ProtocolLibrary {
    private static final ProtocolManager MANAGER = new ProtocolManager();

    private ProtocolLibrary() {}

    public static ProtocolManager getProtocolManager() {
        return MANAGER;
    }
}
