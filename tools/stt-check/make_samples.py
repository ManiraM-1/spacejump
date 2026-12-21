"""Makes sample sentences for the speech check with Google's text-to-speech (CI only)."""
import os
import subprocess
import sys

from gtts import gTTS

SENTENCES = [
    ("en_open_youtube", "en", "Open YouTube and search for Telugu songs"),
    ("en_whatsapp", "en", "Send a WhatsApp message to Ravi saying I will be late"),
    ("en_alarm", "en", "Turn on the flashlight and set an alarm for six thirty"),
    ("en_fast", "en", "Go back, scroll down and tap the second video"),
    ("te_youtube_open", "te", "యూట్యూబ్ ఓపెన్ చెయ్యి"),
    ("te_song", "te", "నాకు ఒక పాట పెట్టు"),
    ("te_whatsapp", "te", "వాట్సాప్ లో రవికి మెసేజ్ పంపు"),
    ("te_back", "te", "వెనక్కి వెళ్ళు"),
]

out = sys.argv[1]
os.makedirs(out, exist_ok=True)
for name, lang, text in SENTENCES:
    mp3 = os.path.join(out, name + ".mp3")
    wav = os.path.join(out, name + ".wav")
    tld = "co.in" if lang == "en" else "com"
    gTTS(text, lang=lang, tld=tld).save(mp3)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", mp3, "-ar", "16000", "-ac", "1", "-c:a", "pcm_s16le", wav], check=True)
    os.remove(mp3)
    print(f"{name}: {text}")
