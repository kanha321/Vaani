# 15 Reference Library and Privacy

Import books, select references per session, and understand model access.

## Import and select

Open vDialer Settings, Assistant Instructions, then Reference library. Import book requires one index and one or more chapter files. Each file must be readable UTF-8 Markdown or plain text and fit within eight KiB. Pick chapters individually or select a folder containing the chapters directly. Vaani copies the book to its private Room database. Opening a cover on the bookshelf shows its files. Editing a file in Downloads after import does not update the private copy.

Select whole books before starting Personal Live. Practice and cellular calls use the same opt-in selection in Call handling settings. Reference lookup is available with Gemini 4 Live at Minimal or its default thinking level. The app sends a compact catalog with IDs, titles, and short summaries. The assistant can request a selected file by its catalog ID. The body is only returned if requested. The imported index is a guide, while the app also builds a separate machine-readable catalog for each session. That generated catalog is limited to four KiB. If a selection exceeds the limit, choose fewer files.

## What the assistant does and does not receive

The imported book is reference material, with no authority to change a task. A factual question lacking a selected source keeps its uncertainty. Reference files are optional. Cellular and Practice calls share the files explicitly saved for calls, while Personal Live uses its own session selection.

The phone uses the full number for Android dialing. The assistant’s structured call context exposes at most the last four digits of an eligible number. The library and typed assistant text apply redaction for number-like content. Live audio and the information spoken or written by people can themselves contain sensitive facts. Treat any selected reference content as potentially visible to Gemini if it is read. API keys, real phone numbers, personal transcripts, and account details are outside the Handbook.
