# Release notes

## Unreleased

_(Nothing yet.)_

## 1.1

### Settings

- The **Messages** menu is now grouped under clear headings: View-once media, Disappearing messages, Unsent messages, Edits, Screenshots, Chat tools and Inbox cleanup. This applies to both the companion app and the in-Instagram menu.
- The three unsent-message options now sit together, and Allow Screenshots in DMs has its own Screenshots group with a note that it works best together with Ghost Mode › Bypass Screenshot Detection.
- New ⓘ icons next to the less obvious options open a short explanation: Hide View Once Opened, Bypass Screenshot Detection, Unlock View-Once/Twice, Keep Disappearing Messages, Allow Screenshots in DMs, Log Unsent Messages, Keep received unsent messages in chat and Keep Edit History.
- The ⓘ texts for Unlock View-Once/Twice and Hide View Once Opened explain how the two options relate.
- The Messages counter in the in-Instagram menu now also counts "Keep received unsent messages in chat", "Show Deleted Messages button" and Hide View Once Opened.
- New texts are available in English and German; other languages fall back to English for now.
- No setting keys changed, so existing backups and settings carry over.

### Messages and view-once

- **Hide View Once Opened** moved from Ghost Mode to the Messages menu, into the View-once media group next to Unlock View-Once/Twice. It still works as a Ghost Mode quick-toggle option, but the Ghost Mode "Enable/Disable all" switch no longer turns it on or off (and no longer counts it).
- **Unlock View-Once/Twice** now also blocks the "seen/replayed" notice over the network, even when Hide View Once Opened is off. Without this, Instagram used up the media on its server and it vanished after a restart or profile switch. Now the unlocked media persists, stays saveable, and the sender does not see it as opened.
- Unlock View-Once/Twice blocks the "seen" notice only at the network level and does not skip Instagram's local "seen" handling, because skipping that made Instagram's own Save wait forever. Only Hide View Once Opened still skips it locally.
- Hide View Once Opened on its own does not keep the media: it still disappears afterwards. To keep it, use Unlock View-Once/Twice.

### Downloads

- Fixed downloading normal posts, photos and videos failing with "Media not found" when the post menu could not pick the post directly. Downloads now fall back to the same lookup the other post menu options use.
- Saving view-once and DM photos/videos works again and is more robust:
  - Save no longer hangs on "Saving…". The media lookup is time-limited, and when it finds nothing, InstaEclipse falls back to a simpler URL lookup (the media itself, then the whole message).
  - Faster saving: Instagram's image list is no longer searched for a larger version when the URL is already full size (about 1 MP or more), and that search is time-limited too.
  - A lookup that times out now stops instead of continuing to run in the background.
- The video download menu now lists "Save cover image" (Instagram's cover image, the thumbnail) instead of "Save photo", next to "Download video" and "Save video frame". It is not a frame of the video: use "Save video frame" to pick one. Photo posts still say "Save photo".

### Fixes

- Fixed a broken German label: „Einmal ansehen“ verbergen (and three similar labels) had a missing closing quotation mark.
- Fixed "Media not found" on normal posts, and the "Saving…" hang on view-once/DM media (see Downloads).
- Fixed unlocked view-once media disappearing after a restart or profile switch (see Messages and view-once).
