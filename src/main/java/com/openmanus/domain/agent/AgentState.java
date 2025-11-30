package com.openmanus.domain.agent;

/**
 * Agent 状态枚举 - 对应 Python: app/schema.py AgentState
 */
public enum AgentState {
    IDLE,       // 空闲
    RUNNING,    // 运行中
    FINISHED,   // 已完成
    ERROR       // 错误
}