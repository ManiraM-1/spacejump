# Security Policy

SpaceJump can see your screen and act on your phone, so security matters.

## Reporting a vulnerability

**Don't open a public issue for security problems.**

Report it privately through GitHub instead:
**[Report a vulnerability](https://github.com/ManiraM-1/spacejump/security/advisories/new)**
(the **Security** tab → **Report a vulnerability**).

Please include what the problem is, the steps to reproduce it, and which build you tested.
You'll get a reply within 7 days. Please give a fix time to ship before you talk about the
problem publicly.

## Supported versions

Only the [latest build](https://github.com/ManiraM-1/spacejump/releases/latest) gets fixes.
Please update before reporting.

## What SpaceJump sends, and where

- **Microphone.** During a voice session, SpaceJump sends speech to the Android speech
  recognizer. Depending on the recognizer, speech may be processed online. On compatible
  Android 13+ devices, Android filters speaker echo locally first. SpaceJump does not save
  microphone recordings to disk or send raw audio to OpenRouter.
- **AI requests.** SpaceJump can send transcripts, alternate guesses, on-screen items and
  screenshots to OpenRouter and the selected model provider. Keep private information
  out of bug reports, including transcripts and screenshots.
- **Between sessions**, the enabled Accessibility service checks on the phone which app is open
  and looks for payment words on the screen, to turn itself off for excluded apps and payment
  screens. Nothing from these checks is sent, and they don't start microphone capture.
- **Wake by name** is off by default. While it is on, the microphone is open between sessions
  too, with the screen on and unlocked. The sound is compared on the phone with the pattern of
  the name, kept in memory for seconds and never stored or sent. After the name, the phone writes
  the sentence down itself. Only when the name is among the words, or its sound was clear and the
  talk ended by itself, does a normal session go on. Otherwise it ends and nothing goes to the AI
  or to Google with your key. Without the on-device speech download, the phone's own recognizer
  writes the sentence down, which may work online.
  The name's pattern is encrypted on the phone; the recordings are not kept.
  The name as it is written goes to the AI and to Google's hearing with your commands, so that it
  knows what it is called. In a session, speech without the name is dropped on the phone, unless a
  task is running or waiting for the user, or it shares a word with a task that ended in the last
  20 seconds: that may be a correction, so Google's hearing and the AI check it.
- **Your profile** is encrypted with its own Android Keystore key and left out of backups. Its
  details are swapped for labels in AI requests, the words sent with your voice to Google, and
  the session log, and painted over in screenshots where SpaceJump finds them. It can miss a
  detail shown in part, in another form or inside a picture.
- **Your OpenRouter key** is encrypted with the Android Keystore on your phone and is only
  sent to OpenRouter.
- SpaceJump has **no servers, accounts, analytics or tracking** of its own.

## Safety features

- SpaceJump checks sensitive actions locally and offers **Cancel** during the countdown
  before sending, posting or deleting. Echo cancellation can miss playback. It cannot
  verify who spoke. Stop the session before leaving the phone unattended.
- The agent cannot change its own Accessibility settings through screen actions.
  SpaceJump uses Android's dedicated switch-off API when it detects an excluded app
  or you turn off access before paying. Only you can turn access back on.
- Detection can be late or incomplete. Handle payments yourself and never dictate PINs.
- When SpaceJump switches its own access off for a payment app, listening for its name ends
  too. The name can never turn access back on.
- A detail from your profile goes into an app only after your yes on a card.
- A session ends after 5 idle minutes. A task has a limit of 30 moves and 20 rounds.
- Say "stop" or use **Stop** on the pill to stop a task. Use **Stop** in the notification
  or on the home screen to end the session and release microphone capture.

## Things that are out of scope

- Apps that deliberately block screen reading, such as many banking apps. SpaceJump can't see
  or act inside them.
- Mistakes the AI model makes in deciding what to tap. Please report those as normal bugs, with
  a redacted excerpt from the session log.
