package com.yingsuo.route;

public enum RouteLoopMode {
    ONCE,
    PING_PONG,
    LOOP;

    public static RouteLoopMode fromName(String name) {
        if (name != null) {
            for (RouteLoopMode mode : values()) {
                if (mode.name().equalsIgnoreCase(name)) {
                    return mode;
                }
            }
        }
        return PING_PONG;
    }
}
