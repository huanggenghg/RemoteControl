## ADDED Requirements

### Requirement: Touch scroll capture on controller
The system SHALL capture touch scroll gestures on the controller device, including the scroll direction, distance, and duration.

#### Scenario: Vertical scroll up detected
- **WHEN** user touches screen and moves finger upward more than 50 pixels
- **THEN** system captures scrollUp action with distance and duration

#### Scenario: Vertical scroll down detected
- **WHEN** user touches screen and moves finger downward more than 50 pixels
- **THEN** system captures scrollDown action with distance and duration

#### Scenario: Horizontal scroll left detected
- **WHEN** user touches screen and moves finger leftward more than 50 pixels
- **THEN** system captures scrollLeft action with distance and duration

#### Scenario: Horizontal scroll right detected
- **WHEN** user touches screen and moves finger rightward more than 50 pixels
- **THEN** system captures scrollRight action with distance and duration

#### Scenario: Short touch ignored for scroll
- **WHEN** user touches screen and moves finger less than 50 pixels
- **THEN** system does NOT trigger scroll action (treats as click)

### Requirement: Scroll command transmission
The system SHALL transmit scroll commands with distance and duration parameters via ZEGO custom commands.

#### Scenario: Scroll command sent with parameters
- **WHEN** scroll gesture is captured on controller
- **THEN** system sends JSON command with action, distance, and duration fields

#### Scenario: Backward compatibility with default values
- **WHEN** scroll command is received without distance or duration
- **THEN** system uses default values (distance=200.0, duration=300ms)

### Requirement: Smooth scroll execution on controlled device
The system SHALL execute smooth scroll gestures on the controlled device using segmented gesture dispatching.

#### Scenario: Scroll executed with captured distance
- **WHEN** controlled device receives scroll command with distance parameter
- **THEN** system executes scroll gesture for the specified distance

#### Scenario: Scroll executed with captured duration
- **WHEN** controlled device receives scroll command with duration parameter
- **THEN** system executes scroll gesture over the specified duration

#### Scenario: Segmented gesture for smooth animation
- **WHEN** scroll duration is longer than 20ms
- **THEN** system splits gesture into 20ms segments for smooth animation

#### Scenario: Fallback for Android N
- **WHEN** device runs Android N (API 24-25)
- **THEN** system executes single gesture instead of segmented gestures
