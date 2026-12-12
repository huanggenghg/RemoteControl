## Why

当前远程滑动功能使用固定距离触发滑动，用户体验不够自然流畅。远程控制端发送滑动命令时，只传递动作类型（如scrollUp），被控端使用固定的默认距离和时长执行滑动。这导致：
1. 滑动距离与用户实际触摸操作不匹配
2. 滑动速度固定，无法实现快速滑动或慢速精确滑动
3. 缺少真实的触摸轨迹模拟，可能被某些应用检测为非人类操作

## What Changes

- 远程控制端捕获用户实际触摸滑动的距离和时长，通过ZEGO命令传递给被控端
- 被控端根据接收到的实际距离和时长，使用微积分方式将滑动分割为小段执行
- 支持自定义滑动参数（距离、时长），实现更自然的远程控制体验
- 优化现有 `dispatchSmoothGesture` 算法，确保各Android版本的兼容性

## Capabilities

### New Capabilities
- `touch-based-scroll`: 基于真实触摸距离的远程滑动功能，捕获控制端的触摸轨迹并传递给被控端执行

### Modified Capabilities
- 无现有spec需要修改

## Impact

**受影响文件：**
- `RemoteControlActivity.kt` - 添加触摸滑动捕获逻辑，发送带距离/时长的命令
- `ZegoBaseActivity.kt` - 解析并传递滑动参数
- `AccessibilityCoreService.kt` - 优化 `dispatchSmoothGesture` 和 `executeGestureStep` 实现

**API变更：**
- ZEGO自定义命令格式扩展：scrollUp/Down/Left/Right 增加 `distance` 和 `duration` 参数

**兼容性：**
- 保持向后兼容，未传递参数时使用默认值
