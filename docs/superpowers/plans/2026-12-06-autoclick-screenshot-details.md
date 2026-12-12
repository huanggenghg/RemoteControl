# AutoClick Screenshot Details Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Record one private screenshot per recorded click, persist the screenshots with the task, and show neighboring screenshots with their saved red arrow segments in task details and full-screen viewing.

**Architecture:** Keep click execution points unchanged and add optional screenshot references to recording snapshots and saved tasks for backward compatibility. Capture through AccessibilityService on API 30+ and a user-authorized MediaProjection foreground service on API 24–29. A repository writes screenshots atomically and adds each arrow segment to the two adjacent image files before the point and image references are committed together. The task detail UI pages through the same saved images and opens one image at a time full-screen.

**Tech Stack:** Kotlin, Android AccessibilityService, MediaProjection, foreground services, Bitmap/Canvas, SharedPreferences/JSON, Jetpack Compose, JUnit, Android instrumentation tests.

## Global Constraints

- Support minSdk 24 and target/compileSdk 36; do not change click coordinates, order, delays, or execution behavior.
- Every screenshot is a separate PNG in app-private storage; do not write screenshots to MediaStore, gallery, network, or task execution payloads.
- On API 24–29 obtain MediaProjection consent before recording and keep the required foreground service active during capture; on API 30+ use AccessibilityService screenshot capability.
- Missing/revoked permission, FLAG_SECURE, capture errors, dimension changes, file errors, or metadata commit errors must reject the current point and preserve the previously committed draft.
- A screenshot reference is optional when reading old task data; tasks with no screenshot references remain executable and show a per-step placeholder in details.
- Draw arrows only when a neighboring point is recorded: split the red arrow at the seam of the two side-by-side original-size images and persist each half into its own PNG. Never create a stitched screenshot.
- Pause, resume, schedule edits, and recovery preserve screenshots. Successful task replacement/deletion clean up only that task’s images; failed writes keep the old images and metadata intact.
- Details open from the task summary only. Keep task action buttons unchanged. Pager displays adjacent image pairs; full-screen shows exactly one selected saved image and exits back to the pager.
- Update the privacy policy, user guide, README, and offline release checklist. Do not claim verification until the listed checks are run.

---

## File Map

- `accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickSequenceStore.kt` — optional screenshot references in the recoverable recording snapshot.
- `accessibilityCore/src/main/java/com/lumostech/accessibilitycore/AccessibilityCoreService.kt` — capture/recording coordination; keep execution and point validation unchanged.
- `accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickCounterIconView.kt` — route recorded click selection into the asynchronous capture-and-commit flow.
- `accessibilityCore/src/main/res/xml/accessibility_config.xml` — core service already declares screenshot capability; preserve its existing setting.
- `autoclick/src/main/res/xml/accessibility_config.xml` — enable screenshot capability for the AutoClick service.
- `autoclick/src/main/AndroidManifest.xml` — declare the API 24–29 MediaProjection foreground service and permissions.
- `autoclick/src/main/java/com/lumostech/autoclick/ClickTask.kt` and `ClickTaskStore.kt` — optional screenshot references in task JSON and compatibility with old JSON.
- `autoclick/src/main/java/com/lumostech/autoclick/ConfirmEventHandler.kt`, `ClickTaskController.kt`, `LegacyTaskRecoveryViewModel.kt` — transfer references on save/recovery and clean image files on successful replacement/deletion.
- New `autoclick/src/main/java/com/lumostech/autoclick/screenshot/` classes — capture provider, MediaProjection service/permission coordinator, private image repository, atomic screenshot transaction, and arrow geometry.
- `autoclick/src/main/java/com/lumostech/autoclick/MainActivity.kt` — permission gate before recording and task-detail/full-screen navigation state.
- `autoclick/src/main/java/com/lumostech/autoclick/ui/AutoclickScreen.kt` — make task summary open details while retaining existing actions.
- New `autoclick/src/main/java/com/lumostech/autoclick/ui/ClickTaskDetailScreen.kt` — adjacent-pair pager, placeholders, and one-image full-screen mode.
- Tests under `accessibilityCore/src/test`, `autoclick/src/test`, and `autoclick/src/androidTest` — serialization, geometry, transaction rollback, permission and UI behavior.
- `autoclick/src/main/res/raw/privacy_policy.txt`, `user_guide.txt`, `autoclick/README.md`, `docs/autoclick/offline-release.md` — user-facing capture/storage and release requirements.

## Task 1: Add backward-compatible screenshot metadata

**Files:**
- Create: `accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickScreenshotRef.kt`
- Modify: `accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickSequenceStore.kt`
- Modify: `autoclick/src/main/java/com/lumostech/autoclick/ClickTask.kt`
- Modify: `autoclick/src/main/java/com/lumostech/autoclick/ClickTaskStore.kt`
- Test: `autoclick/src/test/java/com/lumostech/autoclick/ClickTaskTest.kt`
- Test: `autoclick/src/androidTest/java/com/lumostech/autoclick/ClickTaskIntegrationTest.kt`

**Interfaces:**
- Add `data class ClickScreenshotRef(val fileName: String, val width: Int, val height: Int)` in `accessibilityCore` so the lower-level recording snapshot can store refs without depending on the AutoClick application module; validate a basename-only `.png` filename and positive dimensions.
- Add `screenshotRefs: List<ClickScreenshotRef> = emptyList()` to `ClickTask` and `RecordedClickSnapshot`; `ClickTask` imports the type from `accessibilityCore`.
- Existing task JSON with no `screenshots` key decodes to an empty list. New JSON stores a `screenshots` array of objects with `fileName`, `width`, and `height`.

- [ ] **Step 1: Write compatibility and validation tests**

```kotlin
@Test fun screenshotReferencesMustMatchRecordedPoints() {
    val ref = ClickScreenshotRef("step-0.png", 1080, 2400)
    val task = taskWithOnePoint.copy(screenshotRefs = listOf(ref))
    assertTrue(task.isValid())
    assertFalse(task.copy(screenshotRefs = listOf(ref, ref)).isValid())
    assertFalse(task.copy(screenshotRefs = listOf(ref.copy(fileName = "../outside.png"))).isValid())
}

@Test fun oldTaskJsonWithoutScreenshotsLoadsEmptyReferences() {
    assertTrue(store.save(task))
    val preferences = context.getSharedPreferences("autoclick_task", Context.MODE_PRIVATE)
    val oldJson = JSONObject(preferences.getString("task", null)!!).apply { remove("screenshots") }
    assertTrue(preferences.edit().putString("task", oldJson.toString()).commit())
    assertEquals(emptyList<ClickScreenshotRef>(), ClickTaskStore(context).load()?.screenshotRefs)
}
```

- [ ] **Step 2: Run focused test and confirm it fails**

Run: `.\gradlew.bat :autoclick:testDebugUnitTest --tests com.lumostech.autoclick.ClickTaskTest`
Expected: FAIL because `ClickScreenshotRef` and the optional task field are not implemented.

- [ ] **Step 3: Add the metadata type and optional fields**

```kotlin
data class ClickScreenshotRef(val fileName: String, val width: Int, val height: Int) {
    fun isValid(): Boolean = fileName.endsWith(".png") &&
        !fileName.contains('/') && !fileName.contains('\\') && width > 0 && height > 0
}
```

Add the defaulted list to both snapshot and task data classes. Require either no screenshot refs or exactly one valid reference per point. Encode/decode the JSON list with `optJSONArray("screenshots")`; absent array returns `emptyList()`.

- [ ] **Step 4: Run focused tests**

Run: `.\gradlew.bat :autoclick:testDebugUnitTest --tests com.lumostech.autoclick.ClickTaskTest`
Expected: PASS, including the existing ClickTask tests.

- [ ] **Step 5: Commit the metadata change**

```powershell
git add accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickSequenceStore.kt autoclick/src/main/java/com/lumostech/autoclick/ClickTask.kt autoclick/src/main/java/com/lumostech/autoclick/ClickTaskStore.kt autoclick/src/test/java/com/lumostech/autoclick/ClickTaskTest.kt autoclick/src/androidTest/java/com/lumostech/autoclick/ClickTaskIntegrationTest.kt
git commit -m "feat(autoclick): persist optional click screenshots"
```

## Task 2: Implement private screenshot storage and arrow segmentation

**Files:**
- Create: `autoclick/src/main/java/com/lumostech/autoclick/screenshot/ClickScreenshotRepository.kt`
- Create: `autoclick/src/main/java/com/lumostech/autoclick/screenshot/ArrowSegmenter.kt`
- Test: `autoclick/src/test/java/com/lumostech/autoclick/screenshot/ArrowSegmenterTest.kt`
- Test: `autoclick/src/androidTest/java/com/lumostech/autoclick/screenshot/ClickScreenshotRepositoryTest.kt`

**Interfaces:**
- `ClickScreenshotRepository.writePending(sessionId: String, index: Int, bitmap: Bitmap): PendingScreenshot`
- `ClickScreenshotRepository.addArrow(previous: ClickScreenshotRef, current: ClickScreenshotRef, from: ClickCounterPoint, to: ClickCounterPoint): List<ClickScreenshotRef>` returns updated immutable references for the pair only after both PNG replacements succeed.
- `ClickScreenshotRepository.delete(refs: List<ClickScreenshotRef>)` accepts only validated basenames within its private directory.
- `ArrowSegmenter.split(from: PointF, to: PointF, width: Int, height: Int): ArrowSegments` uses a `2W × H` pair-space with the second point offset by `W`; it returns the left-image and right-image endpoints clipped at seam `x = W`.

- [ ] **Step 1: Test arrow clipping at the seam**

```kotlin
@Test fun arrowIsSplitAtSeamAndKeepsPairSpaceEndpoints() {
    val segments = ArrowSegmenter.split(PointF(20f, 60f), PointF(80f, 140f), width = 100, height = 200)
    assertEquals(PointF(100f, 100f), segments.leftEnd)
    assertEquals(PointF(0f, 100f), segments.rightStart)
    assertEquals(PointF(80f, 140f), segments.rightEnd)
}
```

- [ ] **Step 2: Run the geometry test and confirm it fails**

Run: `.\gradlew.bat :autoclick:testDebugUnitTest --tests com.lumostech.autoclick.screenshot.ArrowSegmenterTest`
Expected: FAIL because `ArrowSegmenter` is not implemented.

- [ ] **Step 3: Implement clipping and atomic PNG replacement**

```kotlin
internal data class ArrowSegments(val leftStart: PointF, val leftEnd: PointF,
    val rightStart: PointF, val rightEnd: PointF)

internal fun splitAtSeam(from: PointF, to: PointF, width: Int): ArrowSegments {
    val target = PointF(to.x + width, to.y)
    val fraction = (width - from.x) / (target.x - from.x)
    val seam = PointF(width.toFloat(), from.y + fraction * (target.y - from.y))
    return ArrowSegments(from, seam, PointF(0f, seam.y), to)
}
```

Draw each clipped line and arrowhead in red on copies of the two existing screenshots. Write both replacement PNGs to temporary files, fsync/close them, then rename both before returning updated refs. On any failure restore the previous files and remove temporary files.

- [ ] **Step 4: Verify geometry and repository rollback**

Run: `.\gradlew.bat :autoclick:testDebugUnitTest --tests com.lumostech.autoclick.screenshot.ArrowSegmenterTest`
Expected: PASS for left-to-right, right-to-left, vertical, and seam-aligned paths. Run `.\gradlew.bat :autoclick:connectedDebugAndroidTest --tests com.lumostech.autoclick.screenshot.ClickScreenshotRepositoryTest` on a connected device.
Expected: PASS; failed replacement leaves both old PNG byte contents unchanged.

- [ ] **Step 5: Commit storage and geometry**

```powershell
git add autoclick/src/main/java/com/lumostech/autoclick/screenshot/ autoclick/src/test/java/com/lumostech/autoclick/screenshot/ArrowSegmenterTest.kt autoclick/src/androidTest/java/com/lumostech/autoclick/screenshot/ClickScreenshotRepositoryTest.kt
git commit -m "feat(autoclick): store screenshots and split click arrows"
```

## Task 3: Add platform screenshot capture and permission readiness

**Files:**
- Create: `autoclick/src/main/java/com/lumostech/autoclick/screenshot/ClickScreenshotCapture.kt`
- Create: `autoclick/src/main/java/com/lumostech/autoclick/screenshot/MediaProjectionCaptureService.kt`
- Create: `autoclick/src/main/java/com/lumostech/autoclick/screenshot/ScreenshotPermissionCoordinator.kt`
- Modify: `autoclick/src/main/res/xml/accessibility_config.xml`
- Modify: `autoclick/src/main/AndroidManifest.xml`
- Test: `autoclick/src/test/java/com/lumostech/autoclick/screenshot/ScreenshotPermissionCoordinatorTest.kt`

**Interfaces:**
- `interface ClickScreenshotCapture { suspend fun capture(): Bitmap }`
- API 30+ implementation calls the attached `AccessibilityService.takeScreenshot` and returns an owned bitmap, or throws a typed capture exception.
- API 24–29 implementation consumes a user-approved projection result held by a foreground service of type `mediaProjection`.
- `ScreenshotPermissionCoordinator.isReady(): Boolean`; the activity launches the permission flow before recording when needed.

- [ ] **Step 1: Test platform gate outcomes**

```kotlin
@Test fun deniedProjectionDoesNotReportCaptureReady() {
    val coordinator = ScreenshotPermissionCoordinator(apiLevel = 29, projectionGranted = false)
    assertFalse(coordinator.isReady())
}

@Test fun api30UsesAccessibilityScreenshotCapability() {
    val coordinator = ScreenshotPermissionCoordinator(apiLevel = 30, accessibilityConnected = true)
    assertTrue(coordinator.isReady())
}
```

- [ ] **Step 2: Run focused test and confirm it fails**

Run: `.\gradlew.bat :autoclick:testDebugUnitTest --tests com.lumostech.autoclick.screenshot.ScreenshotPermissionCoordinatorTest`
Expected: FAIL because the capture coordinator does not exist.

- [ ] **Step 3: Declare capture configuration and add providers**

Set AutoClick `android:canTakeScreenshot="true"`. Declare `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, and a non-exported projection service with `android:foregroundServiceType="mediaProjection"`. Implement the API-specific providers behind `ClickScreenshotCapture`; release projection resources on denial, revocation, service stop, and activity teardown.

```xml
<service
    android:name=".screenshot.MediaProjectionCaptureService"
    android:exported="false"
    android:foregroundServiceType="mediaProjection" />
```

- [ ] **Step 4: Run unit and manifest checks**

Run: `.\gradlew.bat :autoclick:testDebugUnitTest --tests com.lumostech.autoclick.screenshot.ScreenshotPermissionCoordinatorTest :autoclick:processDebugMainManifest`
Expected: PASS; merged manifest contains the mediaProjection service and permissions, and API 30+ configuration enables accessibility screenshots.

- [ ] **Step 5: Commit capture providers and permissions**

```powershell
git add autoclick/src/main/java/com/lumostech/autoclick/screenshot/ autoclick/src/main/res/xml/accessibility_config.xml autoclick/src/main/AndroidManifest.xml autoclick/src/test/java/com/lumostech/autoclick/screenshot/ScreenshotPermissionCoordinatorTest.kt
git commit -m "feat(autoclick): add authorized screenshot capture"
```

## Task 4: Make click capture and draft persistence transactional

**Files:**
- Modify: `accessibilityCore/src/main/java/com/lumostech/accessibilitycore/AccessibilityCoreService.kt`
- Modify: `accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickCounterIconView.kt`
- Create: `accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickRecordingTransaction.kt`
- Modify: `accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickSequenceStore.kt`
- Modify: `autoclick/src/main/java/com/lumostech/autoclick/MainActivity.kt`
- Modify: `autoclick/src/main/java/com/lumostech/autoclick/ClickTaskController.kt`
- Modify: `autoclick/src/main/java/com/lumostech/autoclick/ConfirmEventHandler.kt`
- Modify: `autoclick/src/main/java/com/lumostech/autoclick/LegacyTaskRecoveryViewModel.kt`
- Test: `autoclick/src/androidTest/java/com/lumostech/autoclick/RecordingSessionIntegrationTest.kt`
- Test: `autoclick/src/androidTest/java/com/lumostech/autoclick/ClickTaskIntegrationTest.kt`

**Interfaces:**
- Add `interface ClickRecordingTransaction { fun recordClick(x: Float, y: Float) }` in `accessibilityCore` and `AccessibilityCoreService.setClickRecordingTransaction(transaction: ClickRecordingTransaction?)`. The AutoClick application registers its implementation when the service connects; the overlay calls it instead of appending a point directly. The app implementation launches `commitClickWithScreenshot(x, y)` in its recording coroutine scope.
- `RecordClickResult` is either `Committed(snapshot: RecordedClickSnapshot)` or `Rejected(reason: CaptureFailure)`; a rejected result never changes points, refs, or existing image bytes.
- `ClickSequenceStore.saveSession()` persists points, protection, session ID, and screenshot refs in one recoverable preference commit.

- [ ] **Step 1: Add transaction tests for capture failure and persistence failure**

```kotlin
@Test fun failedCaptureDoesNotAppendPointOrScreenshotReference() = runBlocking {
    val before = service.getRecordedSnapshot()
    capture.failNext(CaptureFailure.PERMISSION_REVOKED)
    assertTrue(recordingCoordinator.commitClickWithScreenshot(100f, 200f) is RecordClickResult.Rejected)
    assertEquals(before, service.getRecordedSnapshot())
}

@Test fun failedSnapshotCommitRestoresPreviousDraftAndImages() = runBlocking {
    store.failNextCommit()
    assertRejectedAndPreviousFilesRemainUnchanged(recordingCoordinator.commitClickWithScreenshot(100f, 200f))
}
```

- [ ] **Step 2: Run integration test and confirm it fails**

Run: `.\gradlew.bat :autoclick:connectedDebugAndroidTest --tests com.lumostech.autoclick.RecordingSessionIntegrationTest`
Expected: FAIL because recording does not yet wait for screenshot capture or commit metadata atomically.

- [ ] **Step 3: Implement ordered capture, arrow update, and commit**

```kotlin
suspend fun commitClickWithScreenshot(x: Float, y: Float): RecordClickResult = recordingMutex.withLock {
    val before = sequenceStore.loadSnapshot()
    val bitmap = capture.capture()
    requireSameDimensions(before.screenshotRefs, bitmap.width, bitmap.height)
    val pending = screenshotRepository.writePending(requireNotNull(before.sessionId), before.points.size, bitmap)
    try {
        val refs = appendArrowIfNeeded(before, pending, ClickCounterPoint(x, y, before.points.size))
        val after = before.copy(points = before.points + ClickCounterPoint(x, y, before.points.size), screenshotRefs = refs)
        if (!sequenceStore.saveSession(after)) throw DraftCommitException()
        RecordClickResult.Committed(after)
    } catch (error: Exception) {
        screenshotRepository.rollback(pending, before.screenshotRefs)
        RecordClickResult.Rejected(error.toCaptureFailure())
    }
}
```

Capture the screen at the accepted overlay tap event and retain that tap’s coordinates/index while capture runs. Commit point and refs only after the PNG and any adjacent arrow updates are durable. Start API 24–29 consent before enabling the recording overlay; a revoked permission or dimension mismatch rejects the click. Extend confirmed and recovered task creation to carry refs; preserve refs for time edits and pause/resume. Delete files only after task replacement/deletion commits successfully.

- [ ] **Step 4: Run recording and task lifecycle integration tests**

Run: `.\gradlew.bat :autoclick:connectedDebugAndroidTest --tests com.lumostech.autoclick.RecordingSessionIntegrationTest --tests com.lumostech.autoclick.ClickTaskIntegrationTest`
Expected: PASS; denied/revoked capture and store failure leave previous draft untouched, while save/recovery/time edit preserve refs and successful delete removes only owned task files.

- [ ] **Step 5: Commit transactional recording**

```powershell
git add accessibilityCore/src/main/java/com/lumostech/accessibilitycore/AccessibilityCoreService.kt accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickCounterIconView.kt accessibilityCore/src/main/java/com/lumostech/accessibilitycore/ClickSequenceStore.kt autoclick/src/main/java/com/lumostech/autoclick/MainActivity.kt autoclick/src/main/java/com/lumostech/autoclick/ClickTaskController.kt autoclick/src/main/java/com/lumostech/autoclick/ConfirmEventHandler.kt autoclick/src/main/java/com/lumostech/autoclick/LegacyTaskRecoveryViewModel.kt autoclick/src/androidTest/java/com/lumostech/autoclick/RecordingSessionIntegrationTest.kt autoclick/src/androidTest/java/com/lumostech/autoclick/ClickTaskIntegrationTest.kt
git commit -m "feat(autoclick): commit clicks with screenshots atomically"
```

## Task 5: Add task details pager and one-image full-screen view

**Files:**
- Create: `autoclick/src/main/java/com/lumostech/autoclick/ui/ClickTaskDetailScreen.kt`
- Modify: `autoclick/src/main/java/com/lumostech/autoclick/ui/AutoclickScreen.kt`
- Modify: `autoclick/src/main/java/com/lumostech/autoclick/MainActivity.kt`
- Test: `autoclick/src/androidTest/java/com/lumostech/autoclick/ClickTaskDetailUiTest.kt`

**Interfaces:**
- `ClickTaskDetailScreen(task: ClickTask, imageLoader: (ClickScreenshotRef) -> ImageBitmap?, onBack: () -> Unit)`
- Pager index `i` displays screenshot `i` and `i + 1` side by side; page count is `maxOf(1, screenshotRefs.size - 1)` for a non-empty task and one placeholder page for empty refs.
- Full-screen state contains one ref and renders that exact saved image; back restores pager index.

- [ ] **Step 1: Write UI behavior tests**

```kotlin
@Test fun taskSummaryOpensDetailsAndActionsRemainAvailable() { /* assert summary click opens detail; action buttons still respond */ }
@Test fun fullScreenShowsOnlySelectedSavedImageAndBackRestoresPager() { /* select image, open, assert one image, back, assert same pair page */ }
@Test fun legacyTaskShowsPlaceholderAndExecutionActions() { /* no refs shows placeholder; task action controls remain enabled */ }
```

- [ ] **Step 2: Run UI tests and confirm they fail**

Run: `.\gradlew.bat :autoclick:connectedDebugAndroidTest --tests com.lumostech.autoclick.ClickTaskDetailUiTest`
Expected: FAIL because no detail route or pager exists.

- [ ] **Step 3: Implement clickable summary, pair pager, and full-screen state**

```kotlin
var detailTask by remember { mutableStateOf<ClickTask?>(null) }
var fullScreenRef by remember { mutableStateOf<ClickScreenshotRef?>(null) }

if (fullScreenRef != null) FullScreenScreenshot(fullScreenRef!!, onBack = { fullScreenRef = null })
else if (detailTask != null) ClickTaskDetailScreen(detailTask!!, imageLoader, onBack = { detailTask = null })
else AutoclickScreen(onTaskSummaryClick = { detailTask = currentTask })
```

Render each pair at matching image height and use only the stored red arrow pixels. Do not draw or regenerate arrows in Compose. Clicking an image enters full-screen for that one ref. Missing/corrupt files render a per-image placeholder; keep task execution actions accessible on the home screen.

- [ ] **Step 4: Run task detail UI tests**

Run: `.\gradlew.bat :autoclick:connectedDebugAndroidTest --tests com.lumostech.autoclick.ClickTaskDetailUiTest`
Expected: PASS; pair paging, one-image full-screen, back navigation, missing-image placeholders, and unchanged task actions are verified.

- [ ] **Step 5: Commit detail UI**

```powershell
git add autoclick/src/main/java/com/lumostech/autoclick/ui/ClickTaskDetailScreen.kt autoclick/src/main/java/com/lumostech/autoclick/ui/AutoclickScreen.kt autoclick/src/main/java/com/lumostech/autoclick/MainActivity.kt autoclick/src/androidTest/java/com/lumostech/autoclick/ClickTaskDetailUiTest.kt
git commit -m "feat(autoclick): add screenshot task details"
```

## Task 6: Update privacy, help, release checks, and run feature verification

**Files:**
- Modify: `autoclick/src/main/res/raw/privacy_policy.txt`
- Modify: `autoclick/src/main/res/raw/user_guide.txt`
- Modify: `autoclick/README.md`
- Modify: `docs/autoclick/offline-release.md`
- Test: relevant existing AutoClick unit and Android instrumentation suites.

- [ ] **Step 1: Document capture and retention behavior**

```text
Privacy policy: screenshots are captured only while recording, with the required system permission, and stored in the app’s private files. They are not uploaded or added to the photo gallery. Deleting/replacing a task removes its associated screenshots after the task change succeeds.
User guide: explain the API 24–29 screen-capture consent dialog, API 30+ accessibility capture, denial/revocation behavior, task details pager, and opening one screenshot full-screen.
Release checklist: verify the merged manifest declares the API 24–29 mediaProjection foreground service and that offline builds do not add network or gallery storage.
```

- [ ] **Step 2: Run required verification**

Run: `.\gradlew.bat :accessibilityCore:testDebugUnitTest :autoclick:testDebugUnitTest :autoclick:assembleDebug`
Expected: PASS. Then run `.\gradlew.bat :autoclick:connectedDebugAndroidTest` on API 29 and API 30+ devices/emulators and complete the manual acceptance checks below.

- [ ] **Step 3: Verify manual acceptance and release notes**

Expected: one tap produces one PNG; the second tap persists arrow halves in the two adjacent files; middle screenshots keep both adjacent arrows; full-screen displays a single selected file; denied/revoked permission and capture/storage failures do not append points; old tasks still run; pause/resume/edit/recovery preserve refs; delete/replacement removes only owned images. Inspect the merged release manifest and verify the documented offline privacy behavior.

- [ ] **Step 4: Commit documentation and final verification record**

```powershell
git add autoclick/src/main/res/raw/privacy_policy.txt autoclick/src/main/res/raw/user_guide.txt autoclick/README.md docs/autoclick/offline-release.md
git commit -m "docs(autoclick): document screenshot recording"
```







