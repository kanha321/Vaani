# Base Dialer — Unit Testing Rules

Standards for fast, deterministic unit tests across the project.

---

## 1. What Qualifies as a Unit Test
A test is a unit test only if **all** of the following hold:
- **Zero Real I/O or Hardware:** No live phone calls, no real `ContentResolver` IPC, no `TelecomManager` binder calls, no ADB commands, and no root PAL calls.
- **Fast & Deterministic:** Runs in milliseconds on the host JVM (or local C test harness) with identical results every run.
- **Single Behavioral Focus:** Verifies one function, reducer transition, or small contract per test.

Tests requiring an actual Android OS, physical radio, or connected phone belong in instrumented tests or manual `logcat`-verified device runs, never in JVM unit tests.

---

## 2. Test Naming & Structure
Strictly follow:
```text
<function>_<condition>_<expectedResult>
```
Examples:
- `normalizeNumber_withSpacesAndDashes_stripsFormatting`
- `callStateReducer_onHoldTransition_updatesActiveCallFlag`
- `recentsFilter_missedOnly_excludesAnsweredCalls`

Structure every test using **Arrange / Act / Assert (AAA)** and prefer multiple focused tests over one multi-assertion test.

---

## 3. Fakeable Dependencies First
Never hardcode static singletons or direct Android framework calls inside domain/viewmodel logic. Wrap Android/system APIs behind small Kotlin interfaces:
- `ContactsRepository` (`FakeContactsRepository` in `dialer/src/test/`)
- `CallLogRepository` (`FakeCallLogRepository` in `dialer/src/test/`)
- `CallController` (`FakeCallController` in `dialer/src/test/`)
- `DialerRoleChecker` (`FakeDialerRoleChecker` in `dialer/src/test/`)

Use fakes with in-memory collections and `MutableStateFlow` so ViewModels, state reducers, and Koin modules test cleanly without mocks or Robolectric wherever possible.
