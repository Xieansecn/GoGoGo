package com.yingsuo.route;

/**
 * 轨迹循环模式。
 */
public enum RouteLoopMode {
    /** 单次运行，到达终点后停止。 */
    ONCE,
    /** 往返折返运行（默认，避免首尾跨距瞬移）。 */
    PING_PONG,
    /** 闭环运行，从终点回到起点后继续循环。 */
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
