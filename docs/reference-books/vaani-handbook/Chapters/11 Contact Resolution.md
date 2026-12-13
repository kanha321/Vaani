# 11 Contact Resolution

Local fuzzy search for saved names, spoken disambiguation, and private numbers.

## Saved contacts

The phone searches the Android contact list locally. Matching considers the whole spoken name, including spacing variants, reordered words, transliteration or phonetic equivalents, and small spelling errors. A recognizer can split a compound name into two words. Vaani can compare its compact form and should preserve all parts of the user’s name while matching. If the whole name cannot be resolved, asking a clarifying question is safer than calling a contact who matches only the last word.

With multiple credible person matches, the assistant presents the alternatives and asks which person. If that contact has multiple numbers, it asks which number, using labels or the number suffix where available. If the user explicitly corrects a name, local aliases and correction history can improve future matching. These are managed in vDialer Settings.

## Direct numbers

A user can dictate a number together with the requested task. The app can also receive a privately entered number. The full destination stays available on the device for confirmation and Android Telecom. The model is given an opaque device reference and, when eligible, at most the last four digits. Short numbers without an eligible suffix stay out of the model context. A device reference is useful inside the current selection flow and is never read aloud.

If contact access is unavailable, grant contact permission for saved names, or use an explicitly entered number. A guessed or ambiguous recipient remains unresolved until the user chooses.
