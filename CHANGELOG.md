# Changelog

Every push to `main` builds a new APK, published on the
[Releases page](https://github.com/ManiraM-1/spacejump/releases).

## Fixes from the first phone test · December 2026

- Calculator sums finish in one go: when the screen changes between key taps, each key is
  found again by its name instead of by an id that has gone out of date.
- Split screen checks the windows on screen instead of trusting Android's answer, and tries
  the "launch beside" route when the split shortcut is refused. It reads both halves once split.
- A sentence cut off on a word like "the" waits for the rest instead of asking what you meant.
- "What are you doing?" and "did you book?" are answered from what was done, not by opening apps.
- "Close everything" uses the recent apps screen's Clear all button, with the countdown.
- Faster rounds: shorter settle wait on busy screens, the model's pauses are capped, smaller
  screenshots, and each round's timing is written to the session log.
- The screen is read again for a moment right after an app opens, instead of failing at once.

## First public release · December 2026

- Voice-driven agent that reads the screen and taps, types, scrolls, opens apps, splits the
  screen, and goes back and home.
- Starts on safe steps while you're still talking.
- 3-second countdown with Cancel before anything that spends money, sends something, or
  deletes data.
- Quick commands: stop, home, back, scroll up, scroll down.
- Status pill at the top of the screen, and a session log in the app.
