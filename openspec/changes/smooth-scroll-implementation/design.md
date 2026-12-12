## Context

当前远程控制应用使用ZEGO SDK进行实时通信，控制端通过自定义命令发送操作指令给被控端。现有滑动实现：

**当前实现流程：**
1. 控制端用户点击滑动按钮（scrollUp/Down/Left/Right）
2. `RemoteControlActivity` 发送简单JSON命令：`{"action": "scrollUp"}`
3. 被控端 `ZegoBaseActivity.onIMRecvCustomCommand` 解析命令
4. 调用 `AccessibilityCoreService.dispatchScrollUp()` 执行固定距离滑动

**现有滑动算法：**
- `dispatchSmoothGesture` 已实现分段滑动（20ms/步，约50fps）
- 使用 `GestureDescription.StrokeDescription` 的 `willContinue` 参数连接连续手势
- 支持 Android O (API 26) 以上版本的连续手势

**约束条件：**
- AccessibilityService 手势执行是异步的，需要回调确认
- Android N (API 24-25) 不支持连续手势，需要降级处理
- ZEGO 命令有大小限制，需保持JSON简洁

## Goals / Non-Goals

**Goals:**
- 捕获控制端用户真实触摸滑动的距离和时长
- 通过ZEGO命令传递滑动参数到被控端
- 被控端根据实际参数执行平滑滑动
- 保持向后兼容，支持默认值

**Non-Goals:**
- 不实现多点触控滑动
- 不实现惯性滑动（fling）物理模拟
- 不修改现有的点击、输入等其他手势功能

## Decisions

### 1. 触摸事件捕获方式

**决定：** 在 `RemoteControlActivity` 中监听 `ACTION_DOWN` → `ACTION_MOVE` → `ACTION_UP` 序列，计算滑动距离和时长。

**理由：**
- 已有 `onTouchEvent` 处理点击事件，可扩展处理滑动
- 不需要额外View或GestureDetector，保持代码简洁

**替代方案：**
- 使用 `GestureDetector` - 增加复杂度，且需要自定义手势识别
- 使用 `OnTouchListener` - 与现有 `onTouchEvent` 冲突

### 2. 滑动方向判断

**决定：** 根据触摸移动的主要方向（水平/垂直）和距离正负判断滑动方向。

**算法：**
```
dx = endX - startX
dy = endY - startY
if (|dx| > |dy|) {
    // 水平滑动
    direction = dx > 0 ? "scrollRight" : "scrollLeft"
    distance = |dx|
} else {
    // 垂直滑动
    direction = dy > 0 ? "scrollDown" : "scrollUp"
    distance = |dy|
}
duration = endTime - startTime
```

### 3. 命令格式

**决定：** 扩展现有JSON格式，增加可选参数。

```json
{
    "action": "scrollUp",
    "distance": 200.0,
    "duration": 300
}
```

**理由：**
- 保持与现有命令格式一致
- 可选参数，向后兼容
- JSON简洁，不占用过多ZEGO命令空间

### 4. 滑动阈值

**决定：** 设置最小滑动距离阈值（50px），小于阈值不触发滑动。

**理由：**
- 避免误触
- 区分点击和滑动操作

## Risks / Trade-offs

| 风险 | 缓解措施 |
|------|----------|
| 触摸事件与现有点击逻辑冲突 | 在 `onTouchEvent` 中优先检测滑动，滑动距离超过阈值才触发滑动，否则保持点击行为 |
| 网络延迟导致滑动响应慢 | 已有 `retryIO` 机制，命令发送失败会重试 |
| 不同屏幕分辨率滑动距离不一致 | 使用像素值传递，被控端直接使用；未来可考虑百分比 |
| Android N 不支持连续手势 | 已有降级处理，单次手势执行完整滑动 |
