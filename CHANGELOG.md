# Changelog

Code pushes build and test an APK. Releases are published by hand from `main` on the
[Releases page](https://github.com/ManiraM-1/spacejump/releases).

## Buttons inside a card · 25 December 2026 (not released)

- "Add it to the cart" failed: the dish was one big card, and its Add button was drawn inside it without
  Android knowing that it is a button. SpaceJump could only tap the middle of the card, and when the AI then
  pointed at the button itself, that tap was refused as the same dead one.
- What looks like a button inside a card is now listed on its own, and gets a real touch where it is.
  Payment, send and self-protection checks look at such a button and at the card it is in.
- A tap somewhere else on a card that didn't react is another try, and no longer refused.
- The same place on a card isn't tapped again when the screen did react the first time, so nothing goes
  into a cart twice. The AI is told what changed and decides.
- "Another one" opened and left five restaurants. The AI couldn't see which steps came before your words and
  which after, so every page looked like the one you had turned down. It now sees where you spoke, what it had
  told you, and what it already opened and went back from.
- "Why not?" no longer gets the same line again. The AI is sent back once to give the reason.

## It waits for the page, not for the clock · 25 December 2026 (not released)

- "Play the newest video in that channel" went in circles. Many apps show an empty page first, only its
  bars and a spinner, and fill it a second or more later. SpaceJump looked too early, so the AI saw only
  the bars, tapped the search box again and lost the results.
- After a step it now waits while the page says it is still loading, and while nothing has changed yet.
  If the page fills while the AI is thinking, that plan is dropped and the AI is asked again at once.
  A page that is there at once is not waited for.
- Something that moved while the AI was thinking is tapped where it is now.
- Losing the results by a wrong tap no longer counts as going in circles: the search runs once more. After
  that it still stops and asks.
- "Carry on" after it stopped starts with a clean slate, and no longer tells the AI that you did your part
  when you didn't. It is understood when it's cut short, and in either language's line.
- When Google's hearing doesn't answer in time, both speech models' lines go to the AI. Before, an English
  line that seemed unfinished could push out a good Telugu one.
- The session log says how many things the page showed, whether it was still loading, and what was tapped.
  It doesn't say what else is on the page. In chat apps the name is left out, and long numbers always are.
- A new check does a whole task in a pretend app with slow pages, on emulators, before and after this change.

## Allow restricted settings is always there · 25 December 2026 (not released)

- **Settings > Allow restricted settings** now always shows under Accessibility on Android 13 and newer.
  Before, it was hidden while the switch was on and after it had once been turned on, so people couldn't
  find it. Only an install from a store, which Android doesn't block, still hides it.
- Its steps open while the switch is on too. They close by themselves only when the switch has just been
  turned on.
- Coming back from Android's settings right after turning the switch on closed the steps at a moment
  Android doesn't allow, which crashed SpaceJump. It now waits until the window is ready.
- The orange mark shows only when the block may be what keeps the switch off. Android doesn't tell an
  app whether it's allowed, so SpaceJump never says that it is.

## The payment switch-off can't be left behind · 25 December 2026 (not released)

- Google Pay blocked a payment because an app's Accessibility was still on. On emulators the old code
  failed in three ways: after SpaceJump crashed twice, its switch stayed on with nothing running to turn it
  off; in a session it went off two seconds late; and a payment window that was slow to start kept it on
  for over four seconds.
- Now the switch goes off before anything else is done, and SpaceJump checks that it really went off. If
  Android refuses, it asks again, and then tells you to do it by hand.
- A payment app is recognised by its window's name, before the app itself answers. Asking the app happens
  on its own thread, so a slow one no longer holds up the switch-off. WhatsApp still stays on for chats.
- After an error of its own, SpaceJump turns its access off and says so. Turn it back on from the notice.
- A speech model could be closed while it was still working when one session ended and the next began at
  once, which can crash the app. It now waits.
- **Copy report** says when the switch is on but SpaceJump isn't running behind it.
- **Copy report** also lists every app whose Accessibility switch Android has on, by name.
- A phone that kills SpaceJump and doesn't start it again can still leave the switch on. No app can turn
  itself off while it isn't running. **Settings > Help > Keep SpaceJump on** has the steps against that.
- A new check opens a pretend payment app on emulators in every state: idle, in a session, after a crash,
  a kill, an update and sleep.

## Correcting a task without the name · 25 December 2026 (not released)

- With Wake by name on, a correction of the task that has just ended needs no name for 20 seconds: "send
  it in English" after a message. It must share a word with that task, come while the phone plays nothing,
  and end by itself. Then Google's hearing must find it meant for the agent, and the AI must have
  something to do about that very task. If any of these fails, nothing is said and nothing changes.
- Every send is still asked about. With Wake by name off, everything stays as it was.

## Privacy in one box, and help when the phone blocks the switch · 25 December 2026 (not released)

- **Settings > Privacy** replaces the long paragraph. It opens a box with what can be sent, what stays
  on the phone, payments and banking, what happens with no session running, and what you control.
- **Settings > Allow restricted settings** appears under Accessibility on Android 13 and newer when
  SpaceJump was installed from a file. Three steps, each with a button that opens
  the right Android screen, and the next one is lit when you come back. Android lets only the user lift
  the block and doesn't tell an app whether it's there.
- The "access is off" message mentions these steps when they may be needed, and **Copy report** says how
  SpaceJump was installed and whether the block may apply.

## Videos don't wake it, and talk isn't a yes · 25 December 2026 (not released)

- A reel woke it: talk that never stops is cut into pieces of ten seconds, and the start of each piece
  counted as someone starting to speak. Now the name counts only at the start of what is said, after half
  a second of quiet. On 4.5 hours of recorded talk and room noise, one-syllable names came up 13 times an
  hour before and once an hour now; longer names from once an hour to once in 14 hours. Real calls are
  caught as often as before. While a video talks without a pause, a call over it isn't heard.
- Then the phone writes the sentence down itself. Unless the name is among the words, or its sound was
  clear and the talk ended by itself, the session ends without a word and nothing is sent.
- When the sound wasn't clear, or the phone was playing something, nothing shows on the screen until
  the words have settled it. That takes up to about three seconds.
- Talk near the phone ("we can do it") was taken for a yes and sent a message. A yes that an AI reads into
  an answer now counts only when the words bear it out: the button's own word in any form, a clear yes,
  or "do it". Anything else gets the question once more.
- When Google can't be reached and both speech models wrote the button's word badly ("పంతో" and "Bamboo"
  for "పంపు"), it is still understood. A refusal always has one more sound and never fits.

## Done when the results show · 25 December 2026 (not released)

- A search that is all you asked for ("show me dosa recipes on YouTube") now ends as soon as its results
  are on the screen. Before, the AI looked again, and often scrolled or opened something first.
- The AI says with each search what is still left to do. With more to do ("... and play the first one"),
  more steps, or results that can't be recognised, it goes on as before.
- Replayed with the waits of a real session, three such tasks ended 2 to 12 seconds sooner.

## The little pilot · 25 December 2026 (not released)

- A small 3D pilot stands on the screen while SpaceJump runs. It thinks while a task is on, throws its
  hands up when the task is done, and falls over when it fails. While SpaceJump only waits, it now and
  then walks a few steps, dances or jumps.
- Hold it to pick it up and put it anywhere; it stays there the next time. Tap it and it jumps. Only the
  pilot itself takes touches, and the bar with its question card always lies over it.
- It is drawn live by the app's own small renderer from one shape file, with no 3D library, so it adds
  about 0.2 MB.
- It steps aside with the bar while SpaceJump touches the screen, is never in the pictures the AI gets,
  and leaves with the session, so also when a payment app turns SpaceJump off.
- **Settings > Little pilot** turns it off.

## It knows its name · 25 December 2026 (not released)

- With Wake by name on, SpaceJump starts something new only when you say its name: "Chintu, open
  YouTube", or the name alone and then what you need. Other talk is dropped on the phone and never sent.
  With the setting off, it takes every command as before.
- In the middle of something nobody has to say the name. While a task runs, or waits for your part, your
  yes, a correction or an answer, what you say goes to that task. Typing never needs the name.
- The name alone gets a short answer at once and is never searched for. It is known by how it's
  written, in either script, and by the sound you taught, so a name that is written down wrong still
  counts. "Message Bob" still means a contact.
- Asked for its name, it says the one you gave it.
- A session started by hand notes in the log whether the name was being listened for, and if not, why.
- "Open YouTube" heard wrong by one speech model opens YouTube when the other one got it right,
  without asking the AI and without asking you what you meant.
- "Close everything" finds a Clear all button that the phone describes as "Clear all , button".
- For the moment one app gives way to another, Android names no app in front. SpaceJump waits up to 0.8 s
  for it, where a step used to fail with "Cannot verify the active app". Payment apps still end
  everything at once, and a screen that stays unknown is still refused.

## Wake by name, and your profile · 25 December 2026 (not released)

### Call it by a name you choose
- **Settings > Wake by name**: type a name, say it three times, and call it from any app. What you say
  in the same breath is the first command: "Chintu, open YouTube". Off until you turn it on, and then
  a small download, once.
- The phone learns the name from your voice, so it can be in any language. It keeps the sound pattern,
  not the recording. Each name gets its own cut-off, measured against everyday speech in the app.
- Two of the three samples have to agree before it wakes. Strict, Normal and Easy move the line.
- It listens only with the screen on and unlocked, and rests during calls and while another app records.
  A session started by name ends after 25 quiet seconds, and it waits for the name again.
- When a payment app opens, it stops with everything else. The name can't turn access back on.
- With it off, nothing of it runs.

### Your profile
- **Settings > Your profile** keeps your name, number, email, addresses and any other detail on the
  phone, encrypted and out of backups. SpaceJump greets you by name.
- The AI gets labels like [phone number]. The phone puts in the real one after your yes on a card, and
  swaps saved details back to labels in screen text, screenshots, the words sent with your voice, and
  the log.
- Passwords, PINs, cards and bank details are turned away.

### Settings
- Settings has the new look of these two pages.

## A changed answer is never a yes, and a sent message is known to be sent · 25 December 2026 (not released)

- An answer that asks for anything the step doesn't do yet ("send it in English") is a correction, not
  a yes, also when it has the button's word in it. SpaceJump asks again with the new message. Whoever
  judges the answer first names what it adds, and only a yes that adds nothing counts. The same goes
  for "yes" or "no" with more words after it that SpaceJump doesn't fully understand.
- After Send, SpaceJump looks for the message in the chat. When it is there, the task can end at once.
  When it is still in its box, SpaceJump says that it didn't go out. The same message is never sent to
  the same chat again unless you ask, and then it asks you first.
- A sent message no longer counts as a search, which ended tasks with "I was going in circles". The
  same words can go to two people in one task.
- In a chat you asked for, a message is asked about right away, also when the AI forgets to mark it.

## Telugu from the first word to the last · 25 December 2026 (not released)

- SpaceJump answers in the language you spoke, not by the letters the words were written in. Gemini
  sometimes writes Telugu in English letters, and then the steps, the question and the final note
  came in English.
- A yes or no that has to be worked out waits for Gemini to hear the sound of it. Before, the phone's
  written lines alone could turn "ఆ పంపు" into a no. The words on the card, and a plain yes or no,
  still count at once, and now also with a yes in front ("అవును పంపు", "ఆ పంపు"). When one of the
  phone's two lines says yes and the other no, neither counts.
- A step you said no to doesn't come back by itself. It is asked about again only when you ask for it.
- The plan made while Gemini listens is kept when only the spelling differs ("message", "మెసేజ్").
- An app's notes, the rules for remembering, and the list of your apps are now found when the words
  come in Telugu letters. Telugu typed in English letters gets Telugu steps.
- The session log starts with the version of SpaceJump.

## Answers, the right person, and asking out loud · 24 December 2026 (not released)

### Your answer is understood
- While SpaceJump asks about a step, the question stays open until your answer is clear. Before,
  anything but an exact yes or no dropped the step and started a new task, which asked again.
- What the card's buttons say always works, in the card's language, also with "bro" stuck on the end.
  That and a plain yes or no count at once, with no AI. Anything else is understood by its meaning,
  from the question, the sound of the answer and both of the phone's lines. There are no new word lists.
- Only a clear yes lets a step run. An unclear answer is asked for once more, silence is a no, and a
  correction ("no, to me") changes the same task.

### Asked out loud, in the words on the card
- The question now has the message and the person in it, and uses the words on the buttons: "Should I
  send “hi” to Ravi?", or the same in Telugu. It is spoken every time: a question like the one before
  it used to stay silent, with only the card on screen.
- SpaceJump's own voice can't answer it. Words that began while it was speaking don't count when they
  sound like what it was saying.

### The right person
- In WhatsApp, the name at the top of the open chat decides who the question names, not the plan. If
  you meant yourself and another chat is open, or you never said that name, SpaceJump goes back
  before asking.
- Words for WhatsApp's search are typed there without a question, and never go out as a message in a
  chat that happens to be open.
- After three questions without a yes, SpaceJump stops and says what is missing.

### Hearing
- Gemini gets as long to answer as in build 92. Build 93 waited a second less, and more answers were lost.
- A question that ends in "is?" no longer waits for more words.

## Fixes from the first phone test · 24 December 2026 (not released)

### WhatsApp messages go out after your yes
- WhatsApp keeps a payment button next to the message box. After a yes to a message, SpaceJump took
  that button for a payment and stopped the whole session. A message now goes ahead when the only
  text box on screen is the chat's own message box.
- Everything about payments stays as strict: payment screens, UPI and PIN screens, WhatsApp's own
  payment pages, and any tap on a pay or payment button still stop SpaceJump. Just before typing it
  checks again that the chat is still open.
- In a chat, the message goes out by the chat's own Send button. The keyboard's Enter key only adds a
  new line there on many phones.

### Telugu tasks are Telugu all the way
- Ask in Telugu, and the steps, the question before sending, problems and the last line are now in
  Telugu too, on the bar and out loud. App names stay as they are. Ask in English, and nothing
  changes. Without a Telugu voice on the phone, everything stays in English.

### Changing brains
- A brain that has no credit left is skipped for ten minutes after its first refusal, also when it's
  the backup. It used to be asked again on every step.
- A change of brain is said once the other brain has really answered, and once more if it runs out of
  credit and the first one carries on.

### Thinking while listening comes back
- One short Google limit used to switch it off for the whole session. Now it rests for a minute, and
  longer each time it happens again. Only the daily limit ends it for the session.

## Listening and thinking at the same time · 24 December 2026 (not released)

### Faster start
- With a Google key saved, Gemini checks what you said (about 1.8 s) and only then did the brain
  start thinking (another 1 to 2 s). Now the brain starts on the phone's own words while Gemini is
  still listening. If Gemini heard the same words, the plan is ready and used at once. If not, it's
  thrown away and the brain plans again from Gemini's words.
- Nothing is tapped, typed, opened or said until Gemini has answered or failed. If Gemini says the
  words weren't meant for SpaceJump, the plan is dropped without a word.
- A plan is used only when the words match, it was made from the right guess, and the screen is
  still the one it was made for. When any of that is unclear, the brain plans again.
- On the free brain, Gemini's hearing and the thinking use the same free Google key. If Google slows
  down or its free limit is reached, or if one minute already has many requests, SpaceJump goes back
  to listening first and thinking after, as in build 90. The same happens for a while after three
  early plans in a row were thrown away. It's never done with a costly main model, and never while a
  task is already running.
- To plan early, the brain gets the phone's guess and the list of what's on screen before Gemini has
  said whether the words were meant for SpaceJump. An early plan that's thrown away costs one more
  AI request.
- The session log says when the brain started early, whether that plan was used, and the time saved.

### Better Telugu
- Two speech models on the phone write down each sentence, one for English and one for Telugu.
  Gemini used to get only one of the two as a hint, and copied its mistakes. Now it gets both as
  equals. Without a Google key, the brain gets both and says which one it went by. No word lists.

### Other languages
- Hindi, Tamil and Kannada were heard by the English speech model once the on-device models were
  downloaded, so they came out as nonsense. They now always use the phone's own recognizer. "Phone
  default" uses the on-device models only when the phone is set to English or Telugu.

### Stop means stop
- "Stop", "no" or "wait", or the Stop button, now also takes back a sentence that Gemini is still
  checking. Before, that sentence could start after the stop.

## Fewer AI calls while you're still talking · 24 December 2026 (not released)

On top of the TalkBack test build.
- When you start with "open…", SpaceJump asks the AI while you're still talking, so the app can open
  sooner. It used to ask again on every new word, up to four times, for the same "open YouTube".
  Now it keeps the first answer while your words still start with "open", and asks again only if
  they change to something else. The app opens at the same word as before; the log says
  "no new model call" for each question it saved.

## TalkBack test build · 24 December 2026 (not released)

For blind users (GitHub issue 9). Everything here switches on only while TalkBack is on; with it off,
SpaceJump looks, sounds and runs exactly as before.
- TalkBack's swipe skips every app's floating bar, so the session notification now shows the step
  SpaceJump is on, with Stop and Mute. When SpaceJump asks before a step, it shows the question with
  only No and Stop. A notification button can never say yes.
- The bar, pill and island buttons are named buttons for TalkBack ("Mute, button", "Stop, button").
  The pill's circle and the island also say what SpaceJump is doing. TalkBack's double-tap now works
  on the pill's buttons too.
- TalkBack reads each new step once ("Opening Swiggy. Step 2 of 4."), never over SpaceJump's own
  voice, and not when SpaceJump just said the same thing. The mic ignores what TalkBack just read.
- A 3-second countdown can't be beaten without sight, so with TalkBack on a step that sends always
  asks on the card, where no answer means no. TalkBack's focus starts on No.

### Fixes from the first phone test (build 81)
- TalkBack reads only where SpaceJump is going ("Opening YouTube", "Searching YouTube") and each new
  step of a goal with several steps ("Step 2 of 4. Pick the biryani."). Taps, scrolls and looks are
  no longer read.
- SpaceJump's own voice is caught in either speech model's version of what was heard. Before, a
  Telugu guess like "అే" for its own "...and play..." stopped it talking and started the task again.
  A stop, wait, yes or no is always taken as the user's.
- A lone short sound like "ఆ" no longer ends in "Something went wrong".
- The session log says what TalkBack read, when its focus went to No, and what the notification
  shows, so a TalkBack test can be checked from the log.

## Top bar test build · 23 December 2026 (not released)

### Mute button
- The top bar has a mic button next to the keyboard. Tap it to mute: SpaceJump hears nothing until
  it's tapped again, and the bar says "Muted". A sentence being spoken when you mute ends there.
- With the phone's recognizer the recognizer stops while muted. With the on-device models the mic
  stays open, but its sound is thrown away at once and never written down or sent.
- Stop stays on the bar. While muted, a 3-second countdown can't hear "stop", so it becomes the
  question card instead, where no answer means no. Tapping Send on the card still works.

### Pill and island (Settings > Top bar)
- Full bar is the default and looks the same as before, apart from the mute button.
- Pill: a small bar with the status circle, mute and stop. Drag it anywhere; tap the circle to open
  the full bar, and tap outside it to fold it back.
- Island: SpaceJump draws its own black island around the selfie camera. It shows moving bars while
  listening, "Muted", or what it's doing. Tap it to open the full bar. A camera in the corner gets
  the island at the top centre, and a phone with no camera hole gets a smaller island there.
  While another app plays music or video, or a call is on, the phone's own island may be showing
  it, so SpaceJump's island moves just below. The phone's island showing anything else, like a
  timer, can't be seen by apps.
- In both, the full bar comes back by itself for a countdown, a question or a "your turn" card.
- A new choice applies from the next session.

## Test build after 74 · 23 December 2026 (not released)

### Fast again
- Build 74 checked every screen for payment labels on the app's main thread, the same thread
  that runs the voice session, reads the screen and opens apps. While a check walked a big app
  like Swiggy, everything else waited, so SpaceJump felt slow and laggy. The check now runs on
  its own thread, and a screen that only updates is checked only in the window that changed.
  Nothing it catches has changed.
- The log now shows how long the checks took in each session, and how long the payment app
  list took to build, so speed can be measured on a real phone.

### No words lost with the phone's recognizer
- Without the on-device speech download, SpaceJump listens with the phone's own recognizer.
  When that recognizer ended a sentence with no final words, or with fewer words than it had
  already shown, the command was lost ("open Swiggy" came out as "Open what?"). SpaceJump now
  keeps the words it already heard, waits longer when a sentence stops on a word like "open"
  that needs more after it, and stops waiting when the recognizer doesn't answer.
- The log says how long each sentence took with the phone's recognizer.
- In Settings, the on-device speech row now says "Download for faster responses". The
  download size is in the prompt that opens.
- The on-device speech models work exactly as before.

### WhatsApp stays on for chatting
- On some phones WhatsApp answers UPI payment links, so build 74 treated it as a payment app
  and turned SpaceJump off the moment WhatsApp opened. WhatsApp (and WhatsApp Business) now
  stay on for chats and messages, and still turn SpaceJump off on WhatsApp Pay screens and the
  UPI PIN pad. Adding WhatsApp to Excluded apps makes the whole app turn SpaceJump off again.
- Google Pay, PhonePe, Paytm, banks and every other app that answers UPI links still turn
  SpaceJump off the moment they open.

## Build 74 · 23 December 2026 (draft, not yet published)

Why each change was made is in [docs/DECISIONS.md](docs/DECISIONS.md), under "Changes in
build 74".

### Stays out of payment screens inside any app

- SpaceJump now turns its own access off on a payment, wallet, bank or UPI PIN screen inside
  any app, not only when a UPI app opens: WhatsApp Pay, Amazon Pay inside the Amazon app, and
  the UPI PIN pad that most UPI apps share.
- WhatsApp, Amazon and similar apps keep working normally for chats and shopping. A button
  that only leads to payments (the rupee button in a chat, the pay tiles on Amazon's home
  page) doesn't turn SpaceJump off. A screen does when it asks for a UPI PIN, CVV or wallet
  secret, when its title says it's a payment screen ("Payments", "Amazon Pay", "UPI Lite"),
  or when several payment labels fill a good part of it. The check runs on the phone only.
- The notice names the app and what SpaceJump saw, like "Payments", so a wrong switch-off
  can be reported exactly.
- Money apps that don't answer UPI links are protected when they open: crypto exchanges and
  wallets (Binance and others), brokers, banks, and any installed app whose name says Pay,
  Bank, Wallet, Crypto, Trading and the like.
- This only adds reasons to turn off. Every app that turned SpaceJump off before still does.
- Cart screens ("Proceed to pay", "Checkout") still stop the voice session and hand back,
  as before, without turning access off.

### Keeps running on phones that close apps

- **Settings → Help → Keep SpaceJump on → Open settings** asks Android to leave SpaceJump
  out of battery saving, opens the phone's Autostart screen where it can (Xiaomi, Redmi,
  POCO, vivo, iQOO, OPPO, realme, OnePlus), or opens app info.

### Clearer settings button and help

- The settings button on the home screen is now a gear. The old drawing looked like a
  light/dark theme switch.
- **Keep SpaceJump on** and the screen that explains why access is off now have bold
  headings, numbered steps and space between sections.

### Help shows only what users need

- **Save screen dump** and **Speech test** are testing tools, so they're gone from
  Settings → Help in this release. Test builds still have them.
- On Xiaomi, Redmi, POCO, vivo, iQOO, OPPO, realme and OnePlus phones, the Autostart step
  under Keep SpaceJump on is marked optional. Other phones don't have that setting, so they
  don't see it.

### Says why Accessibility turned off

- When SpaceJump turns its own access off because a payment app, a UPI app or an excluded
  app opened, a quiet notification names the app and says why. Tapping it opens
  Accessibility settings. When and for which apps SpaceJump turns itself off hasn't changed.
- When the switch is off, the home screen says so. Tapping it shows the reason: a payment
  or excluded app, the "Turn off before paying" button, the switch turned off in Android's
  settings, or the phone closing SpaceJump fully. Android's own record of how the app last
  closed gives the last one.
- **Settings → Help → Keep SpaceJump on** has steps for Xiaomi, Redmi and POCO, vivo and
  iQOO, OPPO, realme and OnePlus, Samsung and other phones, opens SpaceJump's app info, shows
  whether battery saving is on for it, and copies a short report (app version, phone model,
  Android version, the last reason) to paste into a message or an issue.
- Why: after build 66, several people found the switch off and thought it was a bug. When a
  phone fully closes an app (Force stop, a cleaner, a battery saver, or clearing recent apps),
  Android turns that app's Accessibility off.

## Build 66 · 22 December 2026 (draft, not yet published)

Why each change was made is in [docs/DECISIONS.md](docs/DECISIONS.md).

### Asks before it acts

- Before a message, post, call or delete goes out, a card shows what goes out and to whom.
  Say "yes" or tap **Send**. No answer in 30 seconds means no. You can switch back to a
  3-second countdown in **Settings > Before sending or calling**.
- Goals with several parts run step by step. When a part needs you, such as choosing a
  ride, signing in or paying, SpaceJump shows **Your turn** and waits for "carry on".
- Say "remember that…" and SpaceJump keeps it, encrypted on your phone. See and remove
  what it remembers in **Settings > What I remember**.
- Type a command in the box under **Talk**, or tap the keyboard on the pill to type over
  any app.

### Hears you better

- **On-device speech.** Turn it on in **Settings > On-device speech**. SpaceJump downloads
  free English and Telugu models once, about 207 MB, best on Wi-Fi. They aren't inside the
  APK. Until the download finishes, the phone's recognizer is used.
- **Gemini hears your commands** when you save a free Google AI Studio key in **Settings >
  Free Google AI brain**. It fixes most mishearing and ignores talk that isn't meant for
  SpaceJump. With a key saved, your spoken commands are sent to Google.
- One slow answer from Gemini no longer switches it off. It pauses for a minute only when
  your free allowance is used up or there's no internet.
- "Uh, okay, can you please open the camera?" opens the camera at once.
- A lone unclear word, like "done?" heard as "Damn!", is matched by its sound.
- "Um" or talking during a task no longer pauses it. "Wait", "hold on", "stop" or a
  correction still do.
- A phrase the on-device model repeats is shown and used once.

### Faster and steadier

- Your OpenRouter models do the thinking again, even when a Google key is saved. Google's
  free model thinks only without an OpenRouter key, or as the backup when you haven't
  chosen one. Each step goes to one model.
- Steps send the list of on-screen items without a screenshot unless the screen shows
  little text, the last step didn't work, or the model asks to look. In testing, a step took
  about 1 to 1.5 seconds without a screenshot and 4 to 10 seconds with one.
- After each action, SpaceJump waits for the screen to settle and never repeats a step
  that worked. If the screen looks the same afterwards, like a camera after a photo, it
  checks whether the task is done instead of giving up.
- A rate-limited model rests for a minute while the other answers. When a task is stuck,
  the backup model is asked first.
- The APK has unused code and resources removed, so it stays small even with the speech
  engine inside.

### Works in more apps

- Search works inside any app with a search box. On Android 13 and newer, SpaceJump types
  through the keyboard when a box hides itself.
- Swiggy: in testing, SpaceJump searched for a dish, chose one and went to checkout. It
  stopped there, because payments are yours.
- SpaceJump declares itself an accessibility tool, and its banner turns see-through while
  it touches the screen, so apps that ignored it now take its taps.
- If a tap does nothing, SpaceJump taps again like a finger. It never does this on send,
  pay or other sensitive buttons.
- **Settings > Help > Save screen dump** saves what SpaceJump can read on any screen to
  Downloads, to help report an app that doesn't work. It skips payment apps.
- **Settings > Help > Speech test** compares how each speech model hears you. It's part of
  SpaceJump, with no icon of its own.

### Keys

- New Google AI Studio keys starting with `AQ.` work, as well as older `AIza` keys.
- Settings warns when a key belongs to another service.
- No part of a key is written to the session log.

## [Build 30](https://github.com/ManiraM-1/spacejump/releases/tag/build-30) · 21 December 2026

- A reel or the end of SpaceJump's own reply could sound like a new command. On compatible
  Android 13+ phones, SpaceJump now uses native echo cancellation and checks for late
  copies of its replies. You can still talk over playback. If the recognizer can't use
  processed audio, listening continues with the standard microphone.
- The screen could go dark while you were speaking. SpaceJump now keeps it awake during
  detected speech and releases it shortly afterward. The idle timer also counts speech
  on phones that only return the finished sentence.
- Renamed **Payment apps** to **Excluded apps** in Settings. You can choose any app
  that should turn off SpaceJump access when opened. Your saved choices stay the same.

## [Build 23](https://github.com/ManiraM-1/spacejump/releases/tag/build-23) · 21 December 2026

### Payment apps

- Google Pay could block a payment even when SpaceJump wasn't listening. Stopping the
  voice session or turning off screenshots alone didn't clear the warning in testing.
  SpaceJump now switches off its own Accessibility service when it detects a protected
  app, even while idle. Screenshots are still available for everyday tasks.
- Add your bank under **Settings → Payment apps**. Some apps check before SpaceJump
  detects them, so you can also tap **Turn off SpaceJump access before paying** first.
  After paying, close the app and turn SpaceJump back on in Android Accessibility settings.
- SpaceJump stops at common payment buttons and UPI PIN prompts in English and Telugu.

### English and Telugu

- **Auto: English and Telugu** starts in English and follows the words you speak. New
  installs use Auto. Updates keep the language you chose.
- Say "YouTube open cheyyi" or "యూట్యూబ్ ఓపెన్ చెయ్యి". You can mix both languages
  when opening apps, searching or giving instant commands.
- If your phone has no Telugu voice, SpaceJump answers in English.

### Hears you better

- Asks the speech recognizer for up to five guesses per sentence and takes the one that is a
  known command or names an app on your phone ("Google Play", not "Google pay").
- On Android 13 and newer, tells the recognizer to expect your app names and the instant
  commands.
- The quick path only opens names that are apps on your phone; anything else goes to the AI.
- Opening an app while you're still talking only happens when the sentence starts with "open".
- When OpenRouter credits run low, it says so plainly instead of trying the backup model,
  which uses the same account. The log says when the backup model answers.
- More names for the recent apps screen's Clear all button, and the log lists what that screen
  showed when none matched.
- You can talk over it: words that aren't its own voice stop the voice and are heard.
- "Close everything" swipes the app cards away one by one when the phone has no Clear all
  button the screen reader can see, after the same countdown.
- "Did you…?" right after an instant command is answered about that command.
- The same reply isn't spoken twice, and an app that was just opened isn't opened again.
- A screen that hides its content, or one that stops changing, is handed back to you with a
  short spoken note, instead of waiting until it gives up.
- Common apps are also found by their other names, such as "Google Pay" for GPay.
- The AI also sees the recognizer's other guesses for what you just said, so it can pick the
  one that fits the screen ("scroll up" when it heard "scroll update"). Instant commands
  don't wait for this.
- With no internet, it switches to the phone's own offline speech recognizer, if the phone has
  one for your language, and tries online again every minute. AI requests still need internet access.

## Talks back, and stops going round in circles · December 2026

- Speaks its answers, its plan for longer tasks, and short notes on bigger steps. "Be quiet"
  and "talk to me" turn the voice off and on. In this version it paused listening while
  speaking. Build 23 lets you interrupt it.
- Typing replaces what a field already holds. Before, typing a name into a search box that
  already had it made the name twice, so nothing matched and it kept trying.
- Coming back to the exact same screen a third time ends the task, and the AI is told when
  it's been on a screen before and what didn't work there.
- Talks more like a chat: it can just answer questions, gives a short plan and sticks to it,
  and sees the full app list when you ask about your apps.
- Starting early while you're still talking only opens an app now. It no longer presses Back
  or Home on half a sentence.
- Listening goes back to restarting after each sentence, because the long listening session
  missed what was said on some phones. Speech errors are written to the session log.
- Waits 2.5 seconds for words after it hears a voice, instead of 1.5.
- Starting a call gets the countdown, like sending a message.

## Listens when interrupted, and faster · December 2026

- Stops before the next tap as soon as it hears your voice, and plans again from what you
  said. "Wait" pauses, "go on" carries on, "no" stops the current steps.
- Your newest sentence is marked for the AI as a correction of what came before.
- App names that speech gets slightly wrong still find the right app. When two apps fit, it
  asks which one instead of opening a different app.
- A tap that changes nothing is not repeated more than twice, and a task stops after three
  rounds where the screen doesn't change.
- Remembers the last three tasks for three minutes, so "close it" or "I asked you to…" make sense.
- Questions like "could you tell me what you searched for?" are answered without any moves.
- "Open X" and "open X and search for Y" run without the AI. Fewer AI rounds after typing,
  screenshots only when the screen's text isn't enough, shorter AI answers, and the connection
  to the AI is opened when the session starts.
- "Close it" closes the app in front. Replies are one short line without dashes.
- Time spent on a task no longer counts toward the 5-minute idle stop, and the pill warns 30
  seconds before it.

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
