package com.yingsuo.service;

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
