"""Find candidate sounds on Freesound for the tiles that have none.

    uv run --no-project --with numpy python tools/sounds/freesound.py [slot ...]

Public-domain (CC0) sounds only. The key is read from ~/.freesound-key and never printed.
Each find is Freesound's high-quality preview, cut to its first event, made mono and
levelled, then written to assets/candidates/SLOT/; SOURCES.md there says where each is from.
A slot that already has candidates is left alone.
"""
import json, re, subprocess, sys, time, wave
import urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "assets" / "candidates"
RATE = 44100
WANTED = 10
# slot: longest seconds kept, slowest attack allowed, how it is rendered, searches
SLOTS = {
    "hero": (0.45, 0.12, "plain", ["bright bell ding short", "harp pluck", "kalimba note", "glockenspiel note",
                                  "sword unsheathe short", "shield tap metal"]),
    "barrier": (0.35, 0.08, "plain", ["fence hit", "fence rattle", "wood stick hit", "bamboo hit", "gate rattle",
                                     "metal railing hit", "wood plank hit"]),
    "scenery": (0.35, 0.06, "cover", ["wood knock single", "wooden box hit", "barrel hit", "wood crate tap",
                                     "wood block hit", "wooden table knock"]),
    "interfused": (0.6, 0.25, "plain", ["electric zap", "electric spark", "electric shock", "energy zap",
                                       "electric arc", "laser zap short", "electric buzz short"]),
    "helpful-ground": (0.6, 0.2, "plain", ["magic chime", "sparkle", "wind chimes short", "heal spell",
                                          "fairy dust", "magic twinkle", "power up shimmer"]),
    "reach": (0.12, 0.04, "count", ["ui tick", "soft click", "footstep single soft", "wood tick", "short blip",
                                   "bubble pop short"]),
    "incoming": (0.5, 0.2, "plain", ["warning beep short", "alarm short", "siren short", "danger alert short",
                                    "horn blast short", "alert beep"]),
    # Understated ones, heard constantly: the last number is the brightest allowed, in Hz.
    "hero-soft": (0.35, 0.12, "plain", ["cloth movement short", "leather creak short", "soft footstep dirt", "armor foley short",
                                       "backpack foley", "boot step soft", "leather hit", "cloth hit"], 2500),
    "interfused-soft": (0.45, 0.25, "plain", ["low hum short", "wood creak short", "deep pulse", "soft whoosh low",
                                             "branch creak", "sub pulse synth", "stone scrape short", "low magic", "wood creak", "rope creak",
                                             "synth pluck soft low", "dark pulse", "bubble low", "warp low short",
                                             "soft synth blip low", "tree creak"], 2200),
    "incoming-soft": (0.45, 0.2, "plain", ["distant thud", "low rumble short", "muffled drum hit", "deep impact soft",
                                          "heartbeat single", "low tom hit", "earth thump", "distant cannon", "heavy footstep", "rock impact",
                                          "body fall thud", "muffled thump", "dirt impact", "taiko soft"], 1200),
    "incoming-buzz": (0.25, 0.03, "plain", ["short buzz", "low buzz", "electric hum short", "buzz synth short",
                                           "phone vibration", "bee buzz short", "buzzer low", "bass buzz",
                                           "transformer hum", "fly buzz short"], 3000),
    "enemy-range": (0.18, 0.03, "plain", ["muted bass pluck", "low tick", "dull tap", "soft low knock",
                                          "muted string pluck", "deep click", "felt tap", "low woodblock",
                                          "palm mute guitar", "hand drum mute"], 900),
}
CHIMING = re.compile(r"bell|chime|glock|alarm|beep|siren|ding|horn|zap|laser|notification", re.I)
SKIP = re.compile(r"loop|music|ambien|voice|speech|song|vocal|scream|bird|soda|bottle|fire|runway", re.I)


def key():
    return (Path.home() / ".freesound-key").read_text(encoding="utf-8-sig").strip()


def get(url, auth=False):
    headers = {"User-Agent": "sound-picker/1.0"}
    if auth:
        headers["Authorization"] = "Token " + key()
    for attempt in (1, 2, 3):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=30) as r:
                return r.read()
        except OSError as e:
            if attempt == 3 or getattr(e, "code", 500) in (400, 401, 403, 404):
                raise
            time.sleep(3 * attempt)


def search(query):
    q = urllib.parse.urlencode({"query": query, "page_size": 15,
                                "filter": 'license:"Creative Commons 0" duration:[0.05 TO 4]',
                                "fields": "id,name,username,url,duration,tags,previews,license"})
    return json.loads(get("https://freesound.org/apiv2/search/?" + q, True))["results"]


def pool(queries):
    """The searches' results in turn, no more than two by one author."""
    with ThreadPoolExecutor(4) as workers:
        lists = list(workers.map(search, queries))
    out, seen, by = [], set(), {}
    for rank in range(15):
        for q, found in zip(queries, lists):
            if rank >= len(found):
                continue
            s = found[rank]
            if s["id"] in seen or by.get(s["username"], 0) >= 2 or "zero" not in s["license"] \
                    or SKIP.search(s["name"] + " " + " ".join(s["tags"])):
                continue
            seen.add(s["id"])
            by[s["username"]] = by.get(s["username"], 0) + 1
            out.append(dict(s, query=q))
    return out


def decode(data):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", "pipe:0", "-ac", "1", "-ar", str(RATE), "-f", "f32le", "pipe:1"],
                         input=data, capture_output=True, check=True).stdout
    return np.frombuffer(raw, dtype="<f4").astype(float)


def envelope(x, step=220):
    n = len(x) // step
    return np.sqrt((x[:n * step].reshape(n, step) ** 2).mean(axis=1)) + 1e-9, step


def first_event(x, longest, attack):
    """Its first event alone, or the reason it will not do."""
    if len(x) < 2000 or np.abs(x).max() < 0.01:
        return None, "silent"
    env, step = envelope(x)
    top = env.max()
    on = int(np.argmax(env > top * 0.06))
    end = len(env)
    peak = on
    for i in range(on, len(env)):
        if env[i] > env[peak]:
            peak = i
        # fallen well away and rising again: a second knock
        if env[i] < env[peak] * 0.12 and env[peak] > top * 0.35:
            later = np.nonzero(env[i:] > env[peak] * 0.3)[0]
            if len(later):
                end = i + max(1, int(np.argmin(env[i:i + later[0] + 1])))
            break
    live = np.nonzero(env[on:end] > env[on:end].max() * 0.008)[0]
    end = min(end, on + live[-1] + 1)
    y = x[max(0, on * step - 100):end * step][:int(longest * RATE)].copy()
    env2, _ = envelope(y)
    if len(y) < 0.03 * RATE:
        return None, "too short"
    if int(np.argmax(env2 > env2.max() * 0.5)) * step / RATE > attack:
        return None, "slow start"
    y = level(y)
    if len(y) < 0.07 * RATE and longest > 0.35:
        return None, "a bare click"
    if longest != 0.12 and 20 * np.log10(np.sqrt((y ** 2).mean())) < -27:
        return None, "one spike, quiet but for it"
    return y, None


def level(y, rms=-17.0):
    fade = min(len(y) // 3, int(0.05 * RATE))
    y = y.copy()
    y[-fade:] *= np.linspace(1, 0, fade) ** 2
    gain = 10 ** (rms / 20) / np.sqrt((y ** 2).mean())
    return y * min(gain, 0.84 / np.abs(y).max())


def brightness(y):
    power = np.abs(np.fft.rfft(y)) ** 2
    return (power * np.fft.rfftfreq(len(y), 1 / RATE)).sum() / power.sum()


def shaped(y, rate, gain):
    """Played at another rate, then with the gain a frequency asks for."""
    z = np.interp(np.arange(0, len(y) - 1, rate), np.arange(len(y)), y)
    spectrum = np.fft.rfft(z, len(z) * 2)
    return np.fft.irfft(spectrum * gain(np.fft.rfftfreq(len(z) * 2, 1 / RATE)))[:len(z)]


def renders(y, how):
    if how == "cover":  # one object, heavy to light
        heavy = shaped(y, 0.72, lambda f: 1 + 1.5 / (1 + (f / 250) ** 2))
        light = shaped(y, 1.45, lambda f: (f / 700) ** 2 / (1 + (f / 700) ** 2))
        return {"1 good cover": level(heavy), "2 some cover": y, "3 no cover": level(light, -20)}
    if how == "count":  # one tap, two taps
        tap = level(y, -20)
        gap = np.zeros(max(0, int(0.11 * RATE) - len(tap)))
        return {"1 one action": tap, "2 more": np.concatenate([tap, gap, tap])}
    return {"": y}


def save(path, y):
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes((np.clip(y, -1, 1) * 32767).astype("<i2").tobytes())


def run(slot):
    longest, attack, how, queries, *soft = SLOTS[slot]
    folder = OUT / slot
    if folder.exists() and any(folder.glob("*.wav")):
        return slot + ": already has candidates, left alone"
    folder.mkdir(parents=True, exist_ok=True)
    kept, dropped = [], []
    for s in pool(queries):
        if len(kept) == WANTED:
            break
        try:
            y, why = first_event(decode(get(s["previews"]["preview-hq-ogg"])), longest, attack)
        except (OSError, subprocess.CalledProcessError) as e:
            y, why = None, "failed: %s" % e
        if y is not None and soft:
            bright = brightness(y)
            if CHIMING.search(s["name"]):
                y, why = None, "chiming"
            elif not 90 <= bright <= soft[0]:
                y, why = None, "%d Hz" % bright
            else:
                y = level(y, -23)
        if y is None:
            dropped.append("%s (%s)" % (s["name"], why))
            continue
        n = len(kept) + 1
        name = re.sub(r"\.(wav|mp3|ogg|flac|aiff?|m4a)$", "", s["name"], flags=re.I)
        name = re.sub(r"[^A-Za-z0-9]+", " ", name).strip()[:40].strip()
        for part, sound in renders(y, how).items():
            save(folder / (" ".join(filter(None, ["%02d" % n, name, part])) + ".wav"), sound)
        kept.append("%d. %s, by %s. %.2f s. Found by \"%s\". %s" % (n, name, s["username"], len(y) / RATE, s["query"], s["url"]))
    (folder / "SOURCES.md").write_text("# %s\n\nAll CC0, from Freesound.\n\n%s\n" % (slot, "\n".join(kept)), encoding="utf-8")
    return "%s: %d kept\n  %s\n  dropped: %s" % (slot, len(kept), "\n  ".join(kept), "; ".join(dropped) or "none")


if __name__ == "__main__":
    slots = sys.argv[1:] or list(SLOTS)
    with ThreadPoolExecutor(4) as workers:
        for line in workers.map(run, slots):
            print(line)
