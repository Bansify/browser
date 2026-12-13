# Bansify Browser — UI fixes prompt (7 issues)

Give this to the AI with the repository. Each issue is numbered; ask for them one at a time.

---

You are working on **Bansify Browser**, an Android browser built with Kotlin and Jetpack
Compose. Package `com.bansify.browser`, GPL-3.0, minSdk 24. Read `AGENTS.md` first.

Below are seven UI problems reported from a real device. Fix them in the order given. Keep the
changes small and explain in the pull request what you changed and what still needs a device
check.

## Rules that apply to every issue

- Do not add a new dependency. A dependency added for an unrelated feature pulled okhttp into
  the release build and stopped the app from starting.
- Build and install a **minified release APK** before saying it is done. A debug build proves
  nothing.
- New user-facing text goes into `strings.xml`: add it to the default locale first, then to
  `hi` and `mr`. Lint fails otherwise.
- Do not touch `.github/workflows/*`.
- Reuse the existing design tokens (`ui/screens/settings/BansifyTokens.kt`). No new colours.

---

## 1. The new tab has no preview in the tab switcher

A new tab shows a letter "N" and the word "Bansify" instead of a page preview. Every other
tab shows a real preview, so the new tab should too.

- A new tab must have a preview like any other page.
- Until the page has painted, show a neutral placeholder — not a letter and not the app name.
- Do not let it look broken next to the other cards.

## 2. Website previews look squashed

The preview inside a tab card is compressed vertically. It does not look like the page.

- The preview must keep the page's aspect ratio.
- It must not be stretched or squeezed to fit the card.
- It should read like a small screenshot of the page, the way Chrome does it.

## 3. Status bar and tab-screen header are different colours

The Android status bar at the top and the header of the tab switcher use different
backgrounds, so there is a visible seam.

- Make them consistent, in light and dark theme.
- Check every screen that has a top bar, not only the tab switcher.

## 4. Website icons must be shown exactly as they are

Right now the favicon is forced into a fixed background, a forced shape (round or square) and
some colouring. As a result some icons appear as white blobs in dark theme, and icons that
have a different shape are forced into ours.

- Remove the forced background, the forced shape and any tinting.
- A square icon stays square, a circle stays a circle, the original colours stay.
- Leave it uncontrolled: whatever the site provides, show that.
- Do this in **both** places: the tab cards and the most-visited tiles on the home screen.
  On the home screen the icons are also boxed inside a square card — free them as well.
- Also on the home screen: the background behind the search icon (next to "Bansify Browser")
  does not look right in either theme. Fix it.

## 5. Sub-screens need the same two-pill header as the settings main screen

The settings main screen has two pills: the first with the back button, the title and a help
button; the second with the search field. The sub-screens do not follow this.

- Every sub-screen gets the same first pill: back button on one side, help / feedback on the
  other, title in the middle.
- Keep it consistent on every sub-screen, without exception.
- The second pill is only for the settings main screen (search). Sub-screens show their
  content directly below the first pill.
- Right now the heading sits lower and the icon placement differs. Match the main screen.

## 6. Pull to refresh is missing

When a website is open and the user pulls down, nothing happens.

- Implement pull to refresh the way Chrome does it.
- It must not fire by accident while the user is simply scrolling.
- It must also not refuse when the user clearly means to refresh — the gesture should feel
  reliable, not strict.
- Only at the top of the page, and never inside a page that manages its own scrolling.

## 7. Swipe a tab card to close it, like Chrome

In the tab switcher, swiping a card left or right should close that tab, as Chrome does.

- Swipe left or right on a card to close it.
- It must not close by accident during a normal scroll of the grid.
- Require a deliberate swipe, and give visual feedback while swiping so the user knows what
  is about to happen.

---

## Order of work

1. Issue 4 (icons) — smallest and most visible
2. Issue 3 (status bar colour)
3. Issue 1 and 2 (new tab preview, preview aspect ratio)
4. Issue 5 (two-pill headers)
5. Issue 6 (pull to refresh)
6. Issue 7 (swipe to close)

Do them one at a time, each in its own pull request, with the acceptance points above checked
and honestly marked as verified or still needing a device test.
