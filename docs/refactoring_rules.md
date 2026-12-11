# Base Dialer — Refactoring & Line-Limit Rules

Standards for keeping Kotlin, Compose, and C source files small, readable, and modular.

---

## 1. The 150-Line Production Threshold
- **Maximum File Length:** Production source files should not exceed **150 lines**.
- Refactor immediately when any trigger below is met rather than letting screens or services accumulate multiple responsibilities.

---

## 2. Refactoring Triggers
Split a file when any of the following occur:
1. **Line Count Exceeded:** Production code crosses **150 lines**.
2. **Multiple Responsibilities:** One file mixes system APIs (`ContentResolver` / `InCallService`), state management, and UI rendering.
3. **Compound UI Views:** A Compose screen embeds multiple sub-cards, keypad grids, bottom sheets, or custom toolbars inline.
4. **Multi-Stage Processing:** Parsing, filtering/T9 matching, state transitions, and I/O live in one class or file.

---

## 3. Splitting Pattern for Android & Compose
Turn large screens or features into a thin orchestrator file beside focused subcomponents:

```text
ui/recents/
├── RecentsScreen.kt          # Thin orchestrator: collects state & composes slots
├── RecentsUiState.kt         # Immutable UI state & intents
├── RecentsViewModel.kt       # State holder coordinating repository flows
└── components/
    ├── RecentCallRow.kt      # Single call log row card
    └── RecentFilterRow.kt    # Optional lightweight call-type filter bar
```

Keep the orchestrator screen thin (`<Feature>Screen.kt`) with layout assembly and event wiring, while isolating stateful business logic, row cards, dialogs, and Android adapters in separate files.

---

## 4. Exemptions (> 150 Lines Allowed)
Do not split purely to hit a line count if splitting fragments indivisible data or logic:
1. **Test Suites:** Unit tests under `<module>/src/test/` (or inline `#ifdef TEST` / `#[cfg(test)]`) do not count against the 150-line production threshold.
2. **Static Mapping Tables:** Telecom cause-code maps, DTMF keycode tables, or country/formatting lookup tables.
3. **Pure Sealed Hierarchies / Enums:** Exhaustive sealed state/event definitions when all variants belong to one closed contract.
4. **Cohesive C / DSP / Header Parsers:** Single cohesive low-level routines (e.g., WAV RIFF chunk parser or audio frame streamer in `uplink-cli/`).

### Exemption Annotation Syntax
Mark any exempted production file over 150 lines at the top of the file:
```kotlin
// allow-large-file (reason: exhaustive telecom disconnect cause mapping table)
```
