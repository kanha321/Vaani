# Future Scope

This document records proposed Vaani capabilities for future exploration. None of the items below should be read as implemented or committed to a release. Their order follows the ideas captured here, not a delivery priority.

## 1. AI-assisted text messaging

Add an opt-in way to use AI while composing or handling text conversations in vMessages.

- Keep AI context limited to conversations explicitly handled through the AI messaging feature.
- Do not give the AI access to the user's general SMS/MMS history or unrelated conversations.
- Make it clear which conversation is AI-enabled and what content is shared for that interaction.
- Keep ordinary messaging usable without AI and make AI use easy to stop.

## 2. Text-based handling for a second caller

When the user is already on a call and another person calls, Vaani could offer a text-based exchange with the second caller instead of interrupting the active call.

- Where Android, carrier, and messaging permissions allow, Vaani could send a message asking whether the call is important and let the caller reply by text.
- If the caller indicates it is important, notify the user during the active call, for example with vibration or another user-configured alert.
- Otherwise, let the caller leave a text message for the user to read later.
- Respect the user's existing call-waiting behavior and provide settings to enable or disable this feature.

This depends on a supported way to associate the waiting call with a messaging route. The experience must clearly tell the caller they are replying by text, respect SMS permissions and costs, and have a safe fallback when messaging is unavailable.

## 3. Per-contact task context

Let Vaani retain a small amount of context from a task-specific call attempt and use it in a later interaction with the same contact.

- For example, if Vaani was asked to call a contact about a particular task and that person did not answer, retain that task and its outcome.
- If the contact later calls and the user does not answer, Vaani could use the retained task context when handling that incoming call.
- Keep this memory limited to explicitly assigned tasks rather than using general call history or recordings as background context.
- Provide controls to inspect, clear, or disable per-contact context.

Contact matching, how long context remains useful, and what should happen when a contact has multiple numbers need to be defined before implementation.

## 4. Tools Vaani can use during calls

Build a set of bounded actions that Vaani can use in response to what happens during a call.

- A first example is recognizing that a caller says they need to speak urgently and alerting the user, such as by vibration or a notification.
- Each tool should have a clear purpose, the information it needs, and an explicit set of permitted actions.
- Make user-configurable which tools are enabled and how they notify or act.
- Keep the user able to take over or end AI assistance.

Tool actions should be limited to their stated purpose, with sensitive or consequential actions requiring appropriate user authorization.

## 5. Seamless background calling

Allow a Vaani-managed call to continue when the call screen is not in the foreground, with a persistent notification indicating that the call is active.

- While background mode is active, Vaani and the caller may continue communicating over the call, but their audio should not play locally to the user.
- Tapping the ongoing-call notification should reopen the call screen and restore the normal foreground listening experience.
- The notification should make the active call state apparent and provide a clear way to return to the call.
- Handle changes between foreground and background without dropping the call or unintentionally playing private audio through the device.

The implementation must distinguish local audio playback from the audio Vaani needs to hear and send through the call. It must also comply with Android's ongoing-call and foreground-service requirements and behave safely when audio routing changes.
