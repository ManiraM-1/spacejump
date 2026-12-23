# Decisions behind build 66

Build 30 could only do short, simple tasks, and it often misheard me. Between build 30 and
build 66 I rebuilt how SpaceJump hears, thinks and acts, one test build at a time on my
own phone, and I only kept what worked there. This page records what I decided, why, and
what I tried and dropped, so the reasons don't get lost.

For the list of changes, see the [changelog](../CHANGELOG.md).

## Rules I hold the project to

- **Payments are never automated.** SpaceJump finds and fills things, and it can take an
  order all the way to the payment screen, but paying is always mine to do. The payment
  switch-off, the checkout and UPI PIN stops, the hand-back and the protection of
  SpaceJump's own settings stay as strong as they are. In my last test it searched Swiggy,
  picked a good dish and went to checkout, and then the payment safety turned access off.
  That is the behavior I want.
- **Anything that speaks for me waits for my yes.** Sending, calling, posting and deleting
  show a card first. No answer in 30 seconds means no.
- **The default models stay as they are.** DeepSeek V4.1 Flash is the main model and
  GPT-6.1 Terra is the backup. Users can change them in Settings.
- **The app stays small.** Speech models are downloaded on first use, not packed into the
  APK, and can be deleted. The APK has unused code and resources removed, the same way my
  test builds were. I'd rather ask for one download than make everyone install a large app.
- **Speech must be free.** I didn't use paid speech services. The on-device models are
  open source, and Gemini's hearing uses a free Google AI Studio key that each user adds
  themselves.
- **Fix the cause, not the symptom.** When something failed on my phone, I looked for why
  before changing anything, and I didn't accept patches that only cover one case. For
  example, "done?" heard as "Damn!" is fixed by matching short words by how they sound,
  not by a list of mishearings.
- **My test logs become tests.** Each problem from a phone test is replayed as an automated
  test, so it can't come back unnoticed. The tests use made-up names and words, never my
  own details.
- **Nothing ships without a phone test.** A build reaches `main` or the Releases page only
  after I've tried it on my phone and said so.
- **Original code only.** I looked at other phone agents for ideas, but no code was copied.
  No keys or secrets go into the code.

## How it hears

**On-device speech first.** I wanted speech that is fast, free and doesn't need a
company's server. SpaceJump downloads two open-source models the first time you turn on
**Settings > On-device speech**: Moonshine Base for English and AI4Bharat's IndicConformer
for Telugu, about 207 MB in all, best on Wi-Fi. Silero VAD finds where each sentence starts
and ends. Every downloaded file is checked against a fixed SHA-256. I chose Base over Tiny
because in my test on Indian-accented speech it made about a fifth fewer mistakes. The
phone's own recognizer stays as the fallback until the download finishes, or if you turn
on-device speech off.

**Gemini hears each command when I add a Google key.** On my phone, the on-device model
was fast but still misheard my accent and food names. The phone agents I studied that hear
Indian English well send the audio to a large model. So when a Google AI Studio key is
saved, SpaceJump also sends the recording of each command to Gemini, together with the
on-device guess and the names of my apps, and uses Gemini's answer. Gemini also tells
whether a sentence was meant for SpaceJump, so side talk is ignored. Quick commands like
"stop" or "go back" don't wait for Gemini.

The trade-off is privacy: with a key saved, my spoken commands go to Google, and on the free
tier Google may use them to improve its products. Without a key, nothing I say leaves the
phone for hearing.

**One slow answer doesn't switch Gemini off.** In one test Gemini heard me correctly in
1.3 seconds, then answered slowly three times, switched itself off for two minutes, and the
on-device guesses took over. Now a slow answer only affects that one sentence. SpaceJump
pauses Gemini for a minute only when Google says the free allowance is used up, or after
three failures in a row with no internet. The time limit grows with the length of the
sentence. The session log says why each fallback happened.

**Small things that made it feel right.**
- "Uh, okay, can you please open the camera?" opens the camera at once, without the AI.
- A single unclear word is matched by its sound against the commands that make sense at
  that moment, so "done?" is understood even when it's heard as "Damn!".
- Saying "um" or talking while a task runs doesn't pause it. Only "wait", "hold on",
  "stop" or a correction does.
- When the on-device model repeats itself ("Open camera. Open camera. Open camera."),
  the phrase is shown and used once.
- I can ask "what did I ask earlier?" and get a numbered list with times.

## How it thinks

**My own models think first.** For a while, saving a Google key made Google's free
Flash-Lite model the main brain. It was the weakest model, it kept inventing things that
weren't on screen, and its calls competed with Gemini's hearing on the same free key. Now
the OpenRouter models think: DeepSeek, then GPT if DeepSeek fails. Google's free model
thinks only if there's no OpenRouter key, or as the backup when none is chosen.

**Each step goes to one model.** I briefly sent slow steps to both models at once and took
whichever answered first. That doubled the cost on paid models, so it's gone. A model that
hits its rate limit rests for a minute while the other one answers. When a task is stuck,
the stronger backup model is asked first.

**Text first, pictures only when needed.** A screenshot made each step several times
slower: about 1 second with the list of on-screen items alone, and 4 to 9.6 seconds with a
picture. Now each step sends only the list. A small 480 px screenshot goes only when the
screen shows little text, the last step changed nothing or failed, or the model asks to
look.

**Smaller instructions.** The fixed instructions dropped from about 10,000 characters to
about 5,000 and are the same for every request, so the service can cache them. Rules that
only some requests need (Telugu, split screen, memory, earlier requests, app notes) are
sent only with those requests. The safety rules are always sent.

## How it acts

**Settle and check after every action.** After each tap or typed word, SpaceJump waits for
the screen to settle and compares it with before. A step that worked is never repeated.
If the screen looks the same after a step that worked, which happens with a camera after a
photo or a chat after a message, the model is asked once whether the task is done instead
of giving up with "I kept coming back to the same screen".

**Search inside any app.** SpaceJump finds an app's search box, waits for it, and types.
On Android 13 and newer, when a box hides itself from accessibility, it types through the
keyboard instead.

**Apps that hide their screens.** Swiggy and Zomato show almost nothing to accessibility
services. Three things make them work:
- SpaceJump declares itself an accessibility tool, the way Android expects voice-control
  apps to. Android lets apps hide their screens, and ignore touches, from services that
  aren't accessibility tools.
- SpaceJump's own banner and type bar turn see-through during each touch, so the app
  doesn't ignore a touch for being covered.
- If a tap causes no reaction, SpaceJump taps again like a finger. It never does this on
  send, pay or anything sensitive.

Pages of an app that hides its views are told apart by a tiny picture of the screen. Short
notes about Swiggy, Zomato, YouTube and WhatsApp go with requests about those apps.

**Save screen dump.** In **Settings > Help**, **Save screen dump** saves what SpaceJump can
read from any app's screen to Downloads, six seconds after you tap it. It skips payment
apps. That's how I found out why Swiggy ignored taps.

**One app, one icon.** The speech test I used to compare models had its own icon, so
installing SpaceJump showed two apps. It now opens from **Settings > Help > Speech test**.

## Keys

- New Google AI Studio keys start with `AQ.`. Older ones start with `AIza`. Both work.
- Settings says when a key looks like it belongs to another service, for example a Groq
  key in the OpenRouter box.
- No part of a key is ever written to the session log.

## What I tried and dropped

- **The phone's recognizer as a second ear.** I ran it beside the on-device model and
  picked the better result. It returned nothing every time, so I removed it.
- **Flash-Lite as the main brain.** Too weak for real tasks. It's only a fallback now.
- **Racing two models on every slow step.** Doubled the cost. Removed.
- **A screenshot with every step.** Too slow. Pictures go only when needed.
- **Pausing listening while videos play.** I'd rather say "pause" or "next reel" myself.
- **Paid speech services.** Speech has to stay free.
- **Groq as a provider.** I hit its limit quickly and put it aside.
- **A cloud phone or cloud browser.** Too costly to run for everyone.

## Later

- Official app connectors, like Swiggy's, where they exist. The screen method had to work
  on its own first, because most apps don't have one.
- A newer on-device English model and a smaller Telugu model.
- Replaying a finished task without asking the AI again.
- Hosting a model of my own, once the app works the way I want.

## Changes in build 74

After build 66, people who saw my reel told me SpaceJump's Accessibility switch kept turning
off by itself. It didn't happen on my phone, so I looked for the cause in the code and in
Android's own rules before changing anything.

- **Two causes, and they look the same to a user.** SpaceJump turns its own access off when
  a payment app opens. That's on purpose and it stays. Separately, when a phone fully closes
  an app (Force stop, a cleaner, battery saver, or clearing recent apps), Android turns that
  app's Accessibility off. Everyone who answered my poll so far uses a Xiaomi or vivo phone,
  and both makers close apps this way.
- **Say why, every time.** When SpaceJump turns itself off, it now saves which app or screen
  caused it and shows a quiet notification. When the switch is off, the home screen card
  explains why, including when the phone closed SpaceJump. Copy report gives a short text
  with the phone model, Android version and the last reason, and nothing personal.
- **Payment screens inside any app.** In my test, WhatsApp Pay, Amazon Pay inside Amazon
  and Binance didn't switch SpaceJump off, even at the UPI PIN, because those apps don't
  register as UPI apps on my phone. That's a risk, so SpaceJump now also turns off on UPI
  PIN, payment and wallet screens inside any app, and in crypto, broker, bank and wallet
  apps. It only adds reasons to turn off.
- **Chatting and shopping keep working.** My first try turned SpaceJump off the moment
  WhatsApp opened, because one button that leads to payments was enough. Now a screen counts
  only when it asks for a PIN or secret, when its title says payments, or when payment
  labels fill a good part of it.
- **Help stays simple.** The phone steps live under Settings → Help, not in a popup.
  Autostart is optional, and only phones that have it see it. The screen dump and speech
  test are for testing, so they're only in test builds.
- **The settings button is a gear.** The old drawing looked like a light/dark switch.


## Security review, December 2026

After build 74 I went through the whole app looking for security problems: keys, what the
Accessibility service reads and sends, the payment switch-off, Android components, network,
speech model downloads, logs, the build workflows and the repository's history. Most of it
held up. These are the things I changed, and none of them loosens the payment switch-off.

- **Saved reasons never keep screen text.** Build 74 saved up to 60 characters of what it saw
  on a payment screen, and showed them in the notice, the home screen card and the Copy report
  that people paste into issues. A chat message that mentions a UPI PIN, or a title like "Send
  money to" and a name, could end up there. Now only the fixed phrase that matched is kept,
  like "upi pin" or "send money", and the old saved text is deleted on update.
- **New UPI apps are protected at once.** The list of apps that take UPI payments was made
  when access was switched on. An app installed or updated after that, with a name that
  doesn't say Pay or Bank, wasn't protected until access was turned on again. Now SpaceJump
  checks each app the first time it opens, and again when it's installed or updated.
- **Model files must match a checksum.** Every speech model file already had one. A file
  without one used to be kept anyway; now it's refused, so a future model can't skip the check.
- **Builds can't write to the repository.** The build workflow had write access for every
  push, while it ran the project's code. Now builds are read-only, the checkout doesn't keep
  the token, the signing key file is deleted after the build, and a separate publish job that
  runs no project code is the only part that can make a release.
