# 16 Contacts and Messages

What vContacts and vMessages do and how the Android companion routes work.

## vContacts

vContacts reads Android’s Contacts Provider with permission. It supports browsing, search, favorites, and contact details such as numbers, email addresses, organization, job title, and notes. With write permission the user can add, edit, favorite, or delete a contact. Contact actions can call, text, copy a number, or open vDialer History across that contact’s available numbers. If contacts have multiple numbers, the user can pick the right one.

## vMessages

vMessages is an Android SMS and MMS client. When set as the default SMS app, it can receive messages, show notifications, and open a conversation from its provider-backed inbox. The inbox supports search and an unread filter. The composer accepts typed numbers, recipients chosen from contacts, and supported Android message intents, including drafts from a companion. SMS supports multipart messages and available SIM choice. MMS supports image attachments and received attachment downloads where the carrier and device allow.

The conversation shows sent and received messages with their status. Failed messages can offer retry or dismissal, and received attachments can open in a suitable app.

## Across the suite

Companion screens open through Vaani’s app routes. Android’s default contact, dialer, or message app is used for supported actions when needed. Each app owns its own permissions. vMessages provides SMS and MMS features. There is no current Personal Live tool to send texts, and vMessages does not use the vDialer Gemini key to provide message AI features.
