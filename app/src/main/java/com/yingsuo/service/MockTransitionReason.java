package com.yingsuo.service;

/**
 * 位置模拟会话状态迁移原因。
 */
public enum MockTransitionReason {
    NONE,
    USER_START_SINGLE,
    USER_TELEPORT_SINGLE,
    USER_START_ROUTE,
    USER_PAUSE_ROUTE,
    USER_RESUME_ROUTE,
    ROUTE_FINISHED,
    PREEMPTED_BY_SINGLE_POINT,
    USER_STOP_ALL
}
