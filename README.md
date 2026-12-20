<p align="center">
  <img src="docs/icon.png" alt="SpaceJump logo" width="160">
</p>

<h1 align="center">SpaceJump</h1>

<p align="center"><b>Talk to your Android phone. It taps, types and scrolls for you.</b></p>

<p align="center">
  <a href="https://github.com/ManiraM-1/spacejump/releases/latest"><img alt="Download the latest APK" src="https://img.shields.io/badge/download-latest%20APK-9BEA2E?style=for-the-badge&logo=android&logoColor=white"></a>
  <a href="https://github.com/ManiraM-1/spacejump/actions/workflows/build-apk.yml"><img alt="Build status" src="https://img.shields.io/github/actions/workflow/status/ManiraM-1/spacejump/build-apk.yml?branch=main&label=build&style=for-the-badge"></a>
  <img alt="Android 11 or newer" src="https://img.shields.io/badge/android-11%2B-3FB045?style=for-the-badge&logo=android&logoColor=white">
  <a href="LICENSE"><img alt="License: Apache 2.0" src="https://img.shields.io/badge/license-Apache%202.0-232552?style=for-the-badge"></a>
</p>

<h3 align="center">Say what you want. Watch your phone do it.</h3>

SpaceJump is a voice-driven AI agent that operates your Android phone in real time. You tap
**Talk**, leave the app and speak: *"open YouTube and search for lo-fi music"*, *"what's my
battery percentage?"*, *"turn on Wi-Fi"*. SpaceJump reads the screen, decides what to do, and
taps, types and scrolls for you, right on the phone. No computer and no cable needed.

---

## Contents

- [Download](#download)
- [Install](#install)
- [Turn on Accessibility](#turn-on-accessibility)
- [Set up](#set-up)
- [Use it](#use-it)
- [Check that it works](#check-that-it-works)
- [Troubleshooting](#troubleshooting)
- [How it works](#how-it-works)
- [Safety and privacy](#safety-and-privacy)
- [Build it yourself](#build-it-yourself)
- [Contributing](#contributing)
- [License](#license)

---

## Download

**[⬇ Download the latest APK](https://github.com/ManiraM-1/spacejump/releases/latest)**

Open that link **on your phone**, scroll to **Assets**, and tap the file named
`SpaceJump-<number>.apk`. Every change to the code builds a new APK automatically, and the
newest one is always on that page.

**You need:**

- An Android phone with **Android 11 or newer**. Check it in **Settings → About phone →
  Android version**.
- An **OpenRouter account with a little credit**. The AI model runs there, and you pay
  OpenRouter directly for what you use. The [Set up](#set-up) section shows how.

---

## Install

1. Tap the downloaded APK, in your browser's downloads or in the **Files** app.
2. If Android says your browser or Files app **isn't allowed to install unknown apps**, tap
   **Settings**, turn on **Allow from this source**, and go back.
3. Tap **Install**.
4. If **Google Play Protect** warns that it doesn't recognise the developer, tap
   **More details → Install anyway**. This happens with any app installed from outside the
   Play Store.
5. Tap **Open**.

> **Updating later:** download the newer APK and install it over the old one. Your settings
> and key stay.

---

## Turn on Accessibility

SpaceJump uses Android's **Accessibility** permission to read what's on the screen and to tap
and type for you. Without it, the app can't do anything.

1. Open SpaceJump and tap **Open Accessibility settings**.
2. Find the list of installed apps. Its name depends on your phone:

   | Phone | Where SpaceJump is listed |
   |---|---|
   | Samsung | **Installed apps** |
   | Xiaomi, Redmi, POCO | **Downloaded apps** |
   | OnePlus, Oppo, Realme | **Downloaded apps** or **Installed services** |
   | Pixel, Motorola, Nothing | **Downloaded apps** |
   | Vivo, iQOO | **Installed services** |

3. Tap **SpaceJump**, turn the switch **on**, and tap **Allow**.

Turn on **only SpaceJump**. Leave everything else on that page, such as TalkBack, as it is.

### Is the switch greyed out, or does it say "Restricted setting"?

Android 13 and newer block Accessibility for apps installed from an APK file until you allow
it once:

1. Go to **Settings → Apps → SpaceJump**.
2. Tap the **⋮** menu in the top-right corner and choose **Allow restricted settings**.
   Confirm with your PIN or fingerprint.
   *If the menu doesn't show that option, try turning the Accessibility switch on once first,
   then come back to the menu.*
3. Go back to Accessibility and turn SpaceJump on.

---

## Set up

### 1. Get an OpenRouter API key

1. Sign in at **[openrouter.ai](https://openrouter.ai)**. Google sign-in works.
2. Add some credit at **[openrouter.ai/settings/credits](https://openrouter.ai/settings/credits)**.
   A small amount is enough to try it.
3. Create a key at **[openrouter.ai/keys](https://openrouter.ai/keys)**. Name it `SpaceJump`.
   You can also set a spending limit on the key.
4. Copy the key. It starts with `sk-or-`, and OpenRouter shows it only once.

### 2. Save it in the app

1. Open SpaceJump, paste the key into **OpenRouter API key** and tap **Save key**.
2. The line above the box changes to **OpenRouter key: saved**, and the box clears.

The key is encrypted with your phone's Android Keystore. It's never shared with anyone except
OpenRouter.

### 3. Allow the microphone and notifications

- Tap **Allow microphone** and choose **While using the app**.
- When you first tap **Talk**, allow notifications. The notification is what lets SpaceJump
  keep listening while you use other apps.

### 4. Choose models (optional)

The defaults work out of the box:

| | Model | Why |
|---|---|---|
| Main | `deepseek/deepseek-v4.1-flash-1214` | Very fast, so it reacts while you're still talking |
| Backup | `openai/gpt-6.1-terra` | Used automatically if the main model fails |

You can type any other [OpenRouter model](https://openrouter.ai/models) ID that accepts
images. Tap **Save models** afterwards.

**Speech language** starts on **Auto: English and Telugu**, which hears either language or
the two mixed. Pick English or Telugu instead if you only speak one, or if Auto mishears you.

---

## Use it

1. Tap **Talk**. The app goes to the background, and a dark status pill appears at the top
   of the screen.
2. Say what you want, in one sentence, as you'd say it to a person.
3. Say **"stop"**, or tap **Stop** on the pill, to end it.

**Things to try:**

- "Open the calculator and work out 20 times 4"
- "Open YouTube next to the calculator" (split screen)
- "Add a meeting tomorrow at 10 am to my calendar"
- "Open YouTube and search for lo-fi music"
- "Open Settings and turn on dark mode"
- "What's the battery percentage?" (it answers on the pill)
- "Open WhatsApp and send hi to Ravi" (it counts down before sending; see below)

**Instant commands**, which act at once without asking the AI:

| Say | What happens |
|---|---|
| "stop", "cancel", "never mind" | Stops the current task |
| "home", "go home" | Goes to the home screen |
| "back", "go back" | Presses Back |
| "scroll down", "scroll up" | Scrolls the current screen |
| "close everything", "close all apps" | Opens recent apps and taps its Clear all button (after the countdown), then goes home |
| "close it", "close this app" | Closes the app in front from the recent apps screen, then goes home |
| "wait", "hold on" | Pauses the current task and keeps listening |
| "go on", "carry on" | Carries on after "wait" |
| "no", "not that" | Stops what it's doing; your next sentence says what to do instead |
| "be quiet", "stop talking" | Stops speaking out loud (it still shows everything on the pill) |
| "talk to me", "speak" | Speaks out loud again |
| "what are you doing?", "what did you search for?" | Answers from what it has done so far, without opening any app |

**It talks back.** It says its answers out loud, its plan for longer tasks, and short notes
like "Opening YouTube". Taps and scrolls stay silent. While it speaks it doesn't listen, so it
never takes its own voice for yours. You can also just chat with it or ask it things that
don't need the phone.

**Plain requests skip the AI.** "Open YouTube", or "open YouTube and search for lo-fi music",
open straight away. Search works this way in YouTube, Play Store, Maps, Chrome and Spotify.

**App names don't have to be exact.** If speech hears a name slightly wrong, it still finds the
closest app on your phone. When two apps fit, it asks which one you mean instead of guessing.

**Telugu works too.** Say "YouTube open cheyyi", "WhatsApp teruvu" or "YouTube lo Telugu
songs search cheyyi" and it opens the app straight away, even when speech writes the app's name
in Telugu letters. The instant commands also work in Telugu: "aagu" (wait), "aapu" (stop),
"vaddu" (no), "venakki" (back). It answers in the language you spoke. Telugu answers need a
Telugu voice on your phone. Without one, it says so once and answers in English.

**It listens while you talk.** Safe steps, like opening the app you named, start after about
three words. Typing, sending and answers wait until you finish the sentence. If you pause
on a word like "the" or "open", it waits 2 seconds for the rest before acting.

**You can interrupt it.** The moment it hears your voice while it's working, it stops before
the next tap and listens. If it was only noise, it carries on after a second and a half. Your
new sentence corrects the task: *"open Maps"* … *"not Maps, Chrome"*. You can also correct it
within 5 seconds after it finishes, or within 30 seconds after you say "no".

---

## Check that it works

Run through this once after setup:

- [ ] The app shows **Accessibility: on**, **Microphone: allowed** and **OpenRouter key: saved**.
- [ ] Tapping **Talk** sends the app to the background, and the **status pill** appears at the top.
- [ ] While you speak, the pill shows your words in quotes.
- [ ] Say **"open the calculator and work out 20 times 4"**. The calculator opens and shows **80**.
- [ ] Say **"stop"**. The pill shows **Stopped**, then **Listening**.

If a step fails, open SpaceJump and scroll to the **Session log** at the bottom. It shows what
was heard, what the AI replied, and any error.

---

## Troubleshooting

| Problem | Fix |
|---|---|
| Accessibility switch is greyed out | See [Is the switch greyed out?](#is-the-switch-greyed-out-or-does-it-say-restricted-setting) |
| "Turn on SpaceJump in Accessibility settings first" | Accessibility was switched off. Phones sometimes do this after an update or a battery-saver clean-up. Turn it back on. |
| "Add your OpenRouter API key first" | Paste the key and tap **Save key**. |
| **Model Error** with "HTTP 402" | Your OpenRouter credit has run out. Add credit. |
| **Model Error** with "HTTP 401" | The key is wrong or was deleted. Create a new one and save it. |
| **Model Error** with "HTTP 404" or "no endpoints" | That model ID isn't available. Pick another, or reset to the defaults. |
| It doesn't hear me | Check the microphone permission. Some phones also need the **Google** app installed and up to date, because it provides speech recognition. |
| It beeps each time it starts listening | That's Android's speech recognizer. Some phones let you turn the sound off in the Google app's voice settings. |
| Auto mishears the first sentence after I switch language | Auto listens in the language you spoke last. It starts in English, moves to Telugu when it hears Telugu words, and back when you speak English. The first sentence in the new language can come out a little off, and the AI usually still understands it. If you only speak one language, pick it in Settings. |
| It answers in English when I speak Telugu | Your phone has no Telugu voice. Open **Settings**, search for **text to speech**, open the engine's settings, and install Telugu. |
| It doesn't hear me without internet | SpaceJump then uses the phone's offline speech recognizer, which needs your language downloaded. Open **Settings**, search for **offline speech recognition** (on some phones it is under **Google → Voice**), and download your language. |
| It stops listening after a while | Turn off battery optimisation: **Settings → Apps → SpaceJump → Battery → Unrestricted**. |
| Google Pay or a bank app won't pay | These apps refuse to pay while any app has the accessibility permission. Tap **Switch off SpaceJump** on the notification that appears, pay, then turn SpaceJump back on in **Settings → Accessibility**. |
| A banking or payment app shows black | Those apps block screen reading on purpose. SpaceJump can't operate them. |
| "App not installed" when updating | The new APK was signed with a different key. Uninstall SpaceJump, then install the new APK. |

---

## How it works

```mermaid
flowchart LR
    A[You speak] --> B[Android speech<br/>recognizer]
    B -->|words as you say them| C[Agent loop]
    C -->|screenshot +<br/>list of on-screen items| D[Vision model<br/>on OpenRouter]
    D -->|actions, streamed<br/>one line at a time| C
    C -->|tap, type, swipe,<br/>open, back, home| E[Accessibility<br/>service]
    E --> F[Your phone]
    F -->|new screen| C
```

1. **Listen:** Android's built-in speech recognizer turns your voice into text, word by word.
2. **Look:** the Accessibility service takes a screenshot and lists every button, field and
   piece of text on the screen, each with an id and its position on a 0–1000 grid.
3. **Decide:** both go to the AI model, which streams back moves as small JSON objects:

   ```json
   {"do":"launch","app":"Calculator"}
   {"do":"tap","id":12}
   {"do":"type","text":"hello","submit":true,"sensitive":true}
   {"do":"split","app":"YouTube"}
   {"do":"finish","note":"Opened the calculator"}
   ```

4. **Act:** each move runs the moment it arrives, so the phone starts moving before the AI
   has finished replying. If the screen changes under a planned tap, SpaceJump stops and
   looks again instead of tapping blind.
5. **Repeat:** once the screen goes quiet, SpaceJump looks again and asks for the next moves,
   until the AI says `finish`.

Each task is limited to 30 moves and 10 rounds, so it can't run away.

---

## Safety and privacy

- **Risky steps get a 3-second countdown.** Before anything that sends, posts, pays, buys or
  deletes, the pill counts down with a **Cancel** button. SpaceJump checks for these words
  itself, so it doesn't rely on the AI remembering to ask.
- **It never types passwords, PINs or card numbers.** On a UPI or card PIN screen it stops
  and hands over to you.
- **It can't switch itself off or change its own settings,** so an instruction it reads on a
  web page or in a message can't disable it. Text on screen is treated as content, never as a
  command.
- **It stops listening by itself** after 5 minutes without speech.
- **You can always stop it:** say "stop", tap **Stop** on the pill, or use **Stop** in the
  notification.
- **What leaves your phone:** while a session is running, each step sends a screenshot and the
  list of on-screen items to OpenRouter and the model provider you chose. Nothing is sent when
  no session is running. Stop the session before opening anything private.
- **Your key** is stored encrypted on your phone and is only sent to OpenRouter.
- **No accounts, no analytics, no servers of our own.** SpaceJump talks only to OpenRouter.

---

## Build it yourself

### With Android Studio

1. Clone the repo and open the folder in Android Studio.
2. Connect a phone with **USB debugging** on, and press **Run**.

### With GitHub Actions (no Android Studio needed)

Every push builds and tests an APK, through
[`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml), and keeps it under the
run's **Artifacts**. To publish a release, open **Actions → Build APK → Run workflow**, pick
`main`, tick **Publish this build on the Releases page**, and run it. In a fork:

1. Create a signing key on your computer:

   ```bash
   keytool -genkeypair -v -keystore release.jks -alias spacejump -keyalg RSA -keysize 2048 -validity 10000
   ```

2. Add these secrets under **Settings → Secrets and variables → Actions**:

   | Secret | Value |
   |---|---|
   | `SIGNING_KEYSTORE_BASE64` | the key file as base64 (`base64 -w0 release.jks`) |
   | `SIGNING_STORE_PASSWORD` | the keystore password |
   | `SIGNING_KEY_ALIAS` | `spacejump` |
   | `SIGNING_KEY_PASSWORD` | the key password |

3. Push to `main`, or run the workflow from the **Actions** tab.

Without the secrets, builds still work, but each one is signed with a temporary key, so you'd
have to uninstall the app before installing each new build. Never commit the `.jks` file.

### Project layout

```text
app/src/main/java/com/spacejump/app/
├── agent/     the pilot loop, the sensitive-step guard, quick commands
├── model/     moves, the JSON stream parser, the prompt, the OpenRouter planner
├── phone/     reading the screen and acting on it through Accessibility
├── speech/    continuous speech recognition
├── service/   the Accessibility service that runs a session
└── ui/        the main screen and the status pill
```

Unit tests for the move parser run with `./gradlew testDebugUnitTest`.

---

## Contributing

Bug reports, ideas and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) to
get started, and ask questions in [Discussions](https://github.com/ManiraM-1/spacejump/discussions).
Found a security problem? See [SECURITY.md](SECURITY.md).

<a href="https://github.com/ManiraM-1/spacejump/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=ManiraM-1/spacejump" alt="Contributors">
</a>

---

## License

Licensed under the [Apache License 2.0](LICENSE).

SpaceJump is experimental. It acts on your phone for you, so keep an eye on it, especially in
apps where a wrong tap matters.
