# Recovery Key Copy Deck (Part E3)

Plain-language copy rules enforced across every screen and string resource:
- Always say **recovery key** (never `passphrase`, `seed phrase`, or `master password`).
- Always say **saved passwords** and **login**.
- Explain encryption plainly as **only your devices can read it**.
- Never use red error styling for "not set up" or "sync off" states.

| Screen / Element | Resource Key | Final Copy |
|---|---|---|
| Entry row title | `recovery_key_row_title` | Sync & recovery key |
| Entry badge (Off) | `recovery_key_badge_off` | Off |
| Entry badge (On) | `recovery_key_badge_on` | On |
| Entry badge (Locked) | `recovery_key_badge_locked` | Locked |
| Entry subtitle (Off) | `recovery_key_subtitle_off` | Sync off · Saved passwords stay on this phone |
| Entry subtitle (On) | `recovery_key_subtitle_on` | Sync on · Only your devices can read it |
| Entry subtitle (Locked) | `recovery_key_subtitle_locked` | Sync paused · Enter your recovery key |
| Explainer title | `recovery_key_explainer_title` | Keep your saved passwords private |
| Explainer body | `recovery_key_explainer_body` | Your recovery key is 24 simple words that lock your synced logins so only your devices can read it. Bansify never sees your key and cannot reset it for you. |
| Explainer skip note | `recovery_key_explainer_note` | Skip anytime — saved passwords always work on this phone without a recovery key. |
| Explainer primary CTA | `recovery_key_explainer_start` | Create recovery key |
| Explainer secondary CTA | `recovery_key_explainer_unlock` | I already have a recovery key |
| Explainer skip CTA | `recovery_key_explainer_skip` | Keep on this phone only |
| 24-word grid title | `recovery_key_grid_title` | Save your 24-word recovery key |
| 24-word grid body | `recovery_key_grid_body` | Write these words down in order or save a backup file. Screenshots are blocked on this screen. |
| TalkBack cell label | `recovery_key_word_cd_fmt` | word %1$d of 24: %2$s |
| Copy action | `recovery_key_copy_action` | Copy words |
| Copy toast | `recovery_key_copied_toast` | Copied — clipboard clears automatically in 60 seconds |
| Save file action | `recovery_key_save_file_action` | Save as file |
| Grid next CTA | `recovery_key_grid_next` | I saved these words |
| Confirm title | `recovery_key_confirm_title` | Confirm 3 words |
| Confirm body | `recovery_key_confirm_body` | Enter the requested words from your recovery key to make sure your backup is right. |
| Confirm mismatch | `recovery_key_confirm_mismatch` | Those words don't match. Check your backup and try again. |
| No screen lock title | `recovery_key_lock_title` | Set a screen lock first |
| No screen lock body | `recovery_key_lock_body` | To keep your recovery key safe on this phone, turn on a PIN, pattern, or fingerprint lock in Android settings. |
| Biometric unlock title | `recovery_key_bio_title` | Unlock with your screen lock |
| Biometric unlock body | `recovery_key_bio_body` | Allow this phone to unlock synced saved passwords with your fingerprint or PIN so you don't have to type all 24 words each time. |
| Done title | `recovery_key_done_title` | Recovery key ready |
| Done body | `recovery_key_done_body` | Your saved passwords are locked so only your devices can read it. |
| New-device unlock title | `recovery_key_unlock_title` | Enter your recovery key |
| New-device unlock error | `recovery_key_unlock_error` | That recovery key didn't match. Check the words and try again. |
| Lost-key title | `recovery_key_lost_title` | Lost your recovery key? |
| Lost-key body | `recovery_key_lost_body` | Because only your devices can read it, Bansify can't recover a lost key. You can export the logins on this phone first, keep using them on this phone only, or reset sync. |
| Lost-key reset CTA | `recovery_key_lost_reset_button` | Reset recovery key |
| Lost-key reset toast | `recovery_key_reset_done` | Recovery key reset. Saved passwords on this phone are still here. |
