## 1. Controller Side - Touch Capture

- [x] 1.1 Add touch state tracking variables in RemoteControlActivity (startX, startY, startTime, isScrolling)
- [x] 1.2 Implement ACTION_DOWN handler to record touch start position and time
- [x] 1.3 Implement ACTION_MOVE handler to track touch movement
- [x] 1.4 Implement ACTION_UP handler to calculate scroll direction, distance, and duration
- [x] 1.5 Add scroll threshold check (minimum 50px) to distinguish scroll from click
- [x] 1.6 Update sendCustomCommand to include distance and duration parameters

## 2. Communication Layer

- [x] 2.1 Update ZegoBaseActivity.onIMRecvCustomCommand to parse distance and duration from scroll commands
- [x] 2.2 Add default values for distance (200.0) and duration (300ms) when not provided
- [x] 2.3 Pass parsed parameters to performScroll methods

## 3. Controlled Device - Gesture Execution

- [x] 3.1 Verify existing dispatchSmoothGesture implementation handles variable distance/duration
- [x] 3.2 Ensure executeGestureStep correctly calculates step distance based on duration
- [x] 3.3 Test Android N (API 24-25) fallback path for single gesture execution
- [x] 3.4 Add logging for scroll parameters in AccessibilityCoreService

## 4. Testing & Verification

- [x] 4.1 Test vertical scroll (up/down) with various distances
- [x] 4.2 Test horizontal scroll (left/right) with various distances
- [x] 4.3 Test short touch (below threshold) does not trigger scroll
- [x] 4.4 Test backward compatibility with commands without distance/duration
- [x] 4.5 Verify smooth animation on Android O+ devices
