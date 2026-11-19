package org.autojs.autojs.core.accessibility

/**
 * EventBus event posted when the accessibility service connects or disconnects.
 * Moved out of `DrawerFragment.Event` so that the service does not reference the host drawer (docs/inrt-slim/ROADMAP.md P4.2).
 * zh-CN: 无障碍服务连接或断开时经 EventBus 发出的事件. 从 `DrawerFragment.Event` 移出, 使服务不再引用宿主抽屉
 * (docs/inrt-slim/ROADMAP.md P4.2).
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
interface AccessibilityServiceStateChangedEvent
