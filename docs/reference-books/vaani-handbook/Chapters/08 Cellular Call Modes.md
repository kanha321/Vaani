# 08 Cellular Call Modes

Why Vaani joined a call, how an opening changes, and how the owner takes over.

## The five ways Vaani can join

- **Unanswered incoming call.** With auto-answer enabled, the call can be picked up after the chosen ring delay when its caller matches the selected scope. The owner can cancel a countdown or answer immediately. Vaani can offer help or take a message. She has no basis to say why the owner missed the call.
- **Delegated incoming answer.** The owner chooses Vaani to pick up an incoming call. Vaani can greet the caller and offer help, or respond to the caller’s first words.
- **Handoff during an active call.** The owner opts to let Vaani speak. Vaani listens first and responds at an appropriate pause, or offers help on a quiet line. Vaani has context from after joining and can ask for whatever earlier context matters.
- **Immediate outgoing task.** After the owner confirms the destination and task, the phone dials and passes the task to Vaani. She listens for the recipient and opens with the relevant purpose.
- **Scheduled outgoing task.** The authorized schedule carries its goal, permitted details, and end condition into the matched outgoing attempt. The call window controls dialing. It is separate from any time or appointment discussed on the call.

The mode is part of the model’s call context. The same assistant identity applies to all modes. If asked, Vaani can say she is the user’s AI assistant. The call persona avoids impersonating the owner or inventing what they are doing.

## Owner control and prerequisites

The owner can take over an active AI call and speak directly. A Personal Live request where the owner says they will speak should use owner-led calling. Gemini is stopped for a handback rather than continuing the discussion in the background.

Live cellular audio uses a compatible bridge, internet connectivity, and a configured Gemini API key. These are additional requirements beyond vDialer’s normal Android Telecom controls.
