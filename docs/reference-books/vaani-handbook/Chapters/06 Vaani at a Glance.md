# 06 Vaani at a Glance

Suite identity, app ownership, and the limits of each Live session.

## What Vaani is

Vaani is an Android phone, contacts, and messages suite. Vaani is also the name of the AI assistant inside vDialer. Gemini Live supplies the model and spoken responses. The phone owns contact resolution, permissions, real dialing, and scheduling.

| App | Package | What it owns |
| --- | --- | --- |
| vDialer | `com.kanhaji.vaani.dialer` | Cellular calls, Recents, call history, recordings, transcripts, scheduling, Practice call, and Personal Live |
| vContacts | `com.kanhaji.vaani.contacts` | Contact browsing, search, favorites, editing, and phone number picking |
| vMessages | `com.kanhaji.vaani.messages` | SMS and MMS inbox, composing, replies, notifications, and attachments |

The older single-package Vaani app is no longer part of the current suite. The companion apps use the same visual design and can open one another’s screens. Android can handle supported actions when a companion is unavailable.

## What the assistant can do

- Personal Live talks to the phone owner. It can find recipients, help choose among results and SIMs, build a call proposal, and place or schedule a confirmed call. A call can be for the owner to speak or for Vaani to carry out an agreed task.
- Cellular Live talks to the person on the other end of a real call. It receives the reason it joined and, for a delegated outgoing task, the approved brief.
- Practice call rehearses an outgoing task with the phone owner playing the recipient. It uses local mic and speaker audio and places no carrier call.
- Personal Live and Practice call can read references the user selects for that session when the model configuration supports it.

Being able to describe a feature of vContacts or vMessages does not give the Live assistant control over it. Current Personal Live tools cover calls and schedules. SMS sending, editing contacts, and browsing private logs or recordings remain app actions.
