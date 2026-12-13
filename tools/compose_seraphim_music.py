"""
Procedural boss soundtrack for the Celestial Seraphim (Rune Legacy).

Pure numpy synthesis (choir, strings, brass, celesta, tubular bells, timpani, taiko, cymbals)
with a convolution reverb. Writes seamless loops (the reverb tail is folded back onto the start):

  seraphim_phase1.wav  "Omniscient Gaze"        92 BPM, D minor, solemn choir + celesta, builds to brass
  seraphim_phase2.wav  "Judgment of the Heavens" 120 BPM, driving 16th strings, taiko groove, brass theme
  seraphim_phase3.wav  "Supernova"               140 BPM, Phrygian bII, double-time drums, full choir
  seraphim_victory.wav  short D-major (Picardy) ascension sting, not looped

Usage:  python tools/compose_seraphim_music.py <out_dir>
Then encode each WAV to OGG Vorbis into src/main/resources/assets/simpleskills/sounds/music/
with tools/encode_ogg_blender.py (sample-exact loops), or ffmpeg if available.
"""
import os
import sys
import wave

import numpy as np

SR = 48000  # matches Blender's mixdown rate so the OGG encode is sample-exact (no resampling)
RNG = np.random.default_rng(1337)
NOTE = {'C': 0, 'C#': 1, 'Db': 1, 'D': 2, 'D#': 3, 'Eb': 3, 'E': 4, 'F': 5, 'F#': 6, 'Gb': 6,
        'G': 7, 'G#': 8, 'Ab': 8, 'A': 9, 'A#': 10, 'Bb': 10, 'B': 11}


def n(s):
    """'D5' -> MIDI number."""
    return 12 * (int(s[-1]) + 1) + NOTE[s[:-1]]


def mtof(m):
    return 440.0 * 2.0 ** ((m - 69) / 12.0)


CHORDS = {  # root pitch class name, intervals
    'Dm': ('D', (0, 3, 7)), 'Bb': ('Bb', (0, 4, 7)), 'F': ('F', (0, 4, 7)), 'C': ('C', (0, 4, 7)),
    'Gm': ('G', (0, 3, 7)), 'A': ('A', (0, 4, 7)), 'Eb': ('Eb', (0, 4, 7)), 'D': ('D', (0, 4, 7)),
    'Asus': ('A', (0, 5, 7)),
}


def chord_notes(name, octave):
    root, iv = CHORDS[name]
    base = 12 * (octave + 1) + NOTE[root]
    return [base + i for i in iv]


# ------------------------------------------------------------------------------------------
# DSP helpers
# ------------------------------------------------------------------------------------------
def tvec(dur):
    return np.arange(int(dur * SR)) / SR


def env_ar(N, attack, release, sustain_level=1.0):
    e = np.full(N, sustain_level)
    a = max(1, int(attack * SR))
    r = max(1, int(release * SR))
    a = min(a, N)
    e[:a] = np.linspace(0.0, sustain_level, a)
    if r < N:
        e[N - r:] *= np.linspace(1.0, 0.0, r) ** 2
    return e


def fft_filter(x, lo=0.0, hi=SR / 2, soft=0.15):
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1.0 / SR)
    mask = np.ones_like(f)
    if lo > 0:
        mask *= 1.0 / (1.0 + (lo / np.maximum(f, 1.0)) ** (2.0 / soft * 0.3))
    if hi < SR / 2:
        mask *= 1.0 / (1.0 + (f / hi) ** (2.0 / soft * 0.3))
    return np.fft.irfft(X * mask, len(x))


def vibrato_phase(f, t, depth=0.005, rate=5.2, delay=0.35, ph=0.0):
    onset = np.clip((t - delay) / 0.6, 0.0, 1.0)
    inst = f * (1.0 + depth * onset * np.sin(2 * np.pi * rate * t + ph))
    return 2 * np.pi * np.cumsum(inst) / SR


# ------------------------------------------------------------------------------------------
# Instruments (mono numpy arrays)
# ------------------------------------------------------------------------------------------
def formant_gain(freq):
    g = (1.00 * np.exp(-((freq - 760) / 140.0) ** 2)
         + 0.55 * np.exp(-((freq - 1180) / 160.0) ** 2)
         + 0.22 * np.exp(-((freq - 2650) / 260.0) ** 2)
         + 0.06)
    return g


def choir(midi, dur, attack=0.5, release=0.9, bright=1.0):
    """Ensemble 'aah' choir: 3 detuned voices, harmonics shaped by vowel formants, vibrato."""
    t = tvec(dur + release)
    N = len(t)
    f0 = mtof(midi)
    out = np.zeros(N)
    for v, cents in enumerate((-9, 0, 8)):
        f = f0 * 2 ** (cents / 1200.0)
        ph = vibrato_phase(f, t, depth=0.0055, rate=4.8 + v * 0.45, ph=v * 2.1)
        kmax = int(min(4200 * bright, SR / 2 - 200) / f)
        for k in range(1, max(2, kmax)):
            a = formant_gain(k * f) / k ** 0.35
            out += a * np.sin(k * ph + v * 1.3 + k * 0.7)
    e = env_ar(N, attack, release)
    return out * e / 3.0


def strings_spiccato(midi, dur, bright=1.0):
    t = tvec(dur + 0.25)
    N = len(t)
    f0 = mtof(midi)
    out = np.zeros(N)
    for cents in (-6, 6):
        f = f0 * 2 ** (cents / 1200.0)
        kmax = int(min(5200 * bright, 16000) / f)
        for k in range(1, max(2, kmax)):
            out += (1.0 / k) * np.exp(-t * (6.0 + k * 0.9)) * np.sin(2 * np.pi * f * k * t + k)
    e = env_ar(N, 0.004, 0.08)
    return out * e * 0.6


def strings_sustain(midi, dur, attack=0.35):
    t = tvec(dur + 0.7)
    N = len(t)
    f0 = mtof(midi)
    out = np.zeros(N)
    for v, cents in enumerate((-7, 0, 7)):
        f = f0 * 2 ** (cents / 1200.0)
        ph = vibrato_phase(f, t, depth=0.004, rate=5.6 + v * 0.3, ph=v)
        kmax = int(4500 / f)
        for k in range(1, max(2, kmax)):
            out += (1.0 / k) * np.sin(k * ph + v * 0.9 + k * 0.3) * (0.92 ** k)
    return out * env_ar(N, attack, 0.6) / 3.0


def brass(midi, dur, attack=0.07, release=0.25, power=1.0):
    """Brightness follows the envelope (higher harmonics bloom as the note swells) like real brass."""
    t = tvec(dur + release)
    N = len(t)
    f0 = mtof(midi)
    e = env_ar(N, attack, release)
    swell = np.clip(t / (attack * 3.0), 0.0, 1.0) * 0.25 + 0.75
    e = e * swell
    out = np.zeros(N)
    for cents in (-5, 5):
        f = f0 * 2 ** (cents / 1200.0)
        ph = vibrato_phase(f, t, depth=0.003, rate=5.0, delay=0.4)
        kmax = int(4800 / f)
        for k in range(1, max(2, kmax)):
            out += (1.0 / k) * (e ** (1.0 + 0.32 * (k - 1) / power)) * np.sin(k * ph + k * 0.4)
    return np.tanh(out * 1.6) * 0.55


def celesta(midi, dur=1.6):
    t = tvec(dur)
    f = mtof(midi)
    scale = (440.0 / f) ** 0.3
    out = np.zeros(len(t))
    for ratio, amp, dec in ((1, 1.0, 1.3), (2, 0.35, 0.7), (3, 0.16, 0.45), (4.02, 0.08, 0.3), (5.98, 0.04, 0.2)):
        out += amp * np.exp(-t / (dec * scale)) * np.sin(2 * np.pi * f * ratio * t)
    return out * env_ar(len(t), 0.002, 0.05) * 0.5


def bell(midi, dur=4.5):
    t = tvec(dur)
    f = mtof(midi)
    out = np.zeros(len(t))
    for ratio, amp, dec in ((0.5, 0.35, 3.5), (1.0, 1.0, 2.6), (1.19, 0.5, 1.8), (1.56, 0.42, 1.5),
                            (2.0, 0.45, 1.3), (2.51, 0.25, 0.9), (2.66, 0.2, 0.8), (3.01, 0.18, 0.6),
                            (4.1, 0.1, 0.4)):
        out += amp * np.exp(-t / dec) * np.sin(2 * np.pi * f * ratio * t + ratio)
    return out * env_ar(len(t), 0.001, 0.3) * 0.32


def timpani(midi, dur=1.8, vel=1.0):
    t = tvec(dur)
    f = mtof(midi)
    bend = 1.0 + 0.04 * np.exp(-t / 0.05)
    ph = 2 * np.pi * np.cumsum(f * bend) / SR
    out = (np.sin(ph) * np.exp(-t / 0.9) + 0.5 * np.sin(1.5 * ph) * np.exp(-t / 0.4)
           + 0.3 * np.sin(1.99 * ph) * np.exp(-t / 0.3))
    noise = fft_filter(RNG.standard_normal(len(t)), 40, 900) * np.exp(-t / 0.06) * 0.9
    return (out + noise) * vel * 0.7


def taiko(vel=1.0, dur=0.9, tune=1.0):
    t = tvec(dur)
    f = (48.0 + 110.0 * np.exp(-t / 0.035)) * tune
    ph = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(ph) * np.exp(-t / 0.32)
    skin = fft_filter(RNG.standard_normal(len(t)), 60, 1400) * np.exp(-t / 0.045)
    return np.tanh((body * 1.4 + skin * 0.7) * 1.3) * vel * 0.85


def snare(vel=1.0, dur=0.35):
    t = tvec(dur)
    nz = fft_filter(RNG.standard_normal(len(t)), 900, 9000) * np.exp(-t / 0.09)
    tone = np.sin(2 * np.pi * 190 * t) * np.exp(-t / 0.05)
    return (nz * 0.55 + tone * 0.6) * vel * 0.6


def hat(vel=1.0, dur=0.12):
    t = tvec(dur)
    return fft_filter(RNG.standard_normal(len(t)), 6000, 16000) * np.exp(-t / 0.03) * vel * 0.25


def crash(vel=1.0, dur=3.0):
    t = tvec(dur)
    nz = fft_filter(RNG.standard_normal(len(t)), 3000, 15000)
    shimmer = 1.0 + 0.3 * np.sin(2 * np.pi * 7 * t)
    return nz * np.exp(-t / 1.1) * shimmer * vel * 0.32


def swell(dur, vel=1.0):
    """Reverse-cymbal / noise riser leading into a downbeat."""
    t = tvec(dur)
    nz = fft_filter(RNG.standard_normal(len(t)), 2500, 14000)
    e = (t / dur) ** 2.6
    return nz * e * vel * 0.35


def sub_bass(midi, dur):
    t = tvec(dur + 0.2)
    f = mtof(midi)
    out = np.sin(2 * np.pi * f * t) + 0.25 * np.sin(4 * np.pi * f * t)
    return np.tanh(out * 1.2) * env_ar(len(t), 0.02, 0.18) * 0.55


def boom(dur=3.5):
    """Cinematic low impact (for downbeats of big sections)."""
    t = tvec(dur)
    f = 30.0 + 60.0 * np.exp(-t / 0.15)
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.tanh(np.sin(ph) * np.exp(-t / 0.9) * 2.0) * 0.8


# ------------------------------------------------------------------------------------------
# Arrangement container
# ------------------------------------------------------------------------------------------
class Song:
    def __init__(self, bpm, bars, tail=4.5, beats_per_bar=4):
        self.bpm = bpm
        self.spb = 60.0 / bpm
        self.bar = self.spb * beats_per_bar
        # Loop length snapped to whole 10 ms blocks so the encoder's frame grid ends exactly on the loop
        block = SR // 100
        self.loop_len = int(round(bars * self.bar * SR / block)) * block
        self.N = self.loop_len + int(tail * SR)
        self.stems = {}

    def at(self, bar, beat=0.0):
        return bar * self.bar + beat * self.spb

    def add(self, stem, time_s, sig, pan=0.0, gain=1.0):
        if stem not in self.stems:
            self.stems[stem] = np.zeros((2, self.N))
        buf = self.stems[stem]
        i = int(time_s * SR)
        if i >= self.N or i < 0:
            return
        sig = sig[: self.N - i] * gain
        theta = (pan + 1.0) * np.pi / 4.0
        buf[0, i:i + len(sig)] += sig * np.cos(theta) * 1.414
        buf[1, i:i + len(sig)] += sig * np.sin(theta) * 1.414


def make_ir(rt=3.0, length=3.6, predelay=0.028, bright_rt=1.4):
    N = int(length * SR)
    t = np.arange(N) / SR
    ir = np.zeros((2, N + int(predelay * SR)))
    for ch in range(2):
        nz = RNG.standard_normal(N)
        low = fft_filter(nz, 0, 3500)
        high = nz - low
        tail = low * np.exp(-6.9 * t / rt) + high * np.exp(-6.9 * t / bright_rt) * 0.6
        # early reflections
        for d, g in ((0.011, 0.5), (0.019, 0.4), (0.027, 0.32), (0.041, 0.25)):
            k = int((d + ch * 0.003) * SR)
            tail[k] += g * 6
        ir[ch, int(predelay * SR):] = tail
    ir /= np.sqrt((ir ** 2).sum(axis=1, keepdims=True))
    return ir


def convolve(x, ir):
    n_fft = 1 << int(np.ceil(np.log2(len(x) + len(ir))))
    y = np.fft.irfft(np.fft.rfft(x, n_fft) * np.fft.rfft(ir, n_fft), n_fft)
    return y[: len(x)]


def master_eq(x):
    """High-pass the rumble, tame the low-mids around 80-200 Hz, add presence and air on top."""
    X = np.fft.rfft(x, axis=1)
    f = np.maximum(np.fft.rfftfreq(x.shape[1], 1.0 / SR), 1.0)
    g = 1.0 / (1.0 + (32.0 / f) ** 4)
    g *= 1.0 - 0.45 * np.exp(-(np.log2(f / 110.0) ** 2) / 0.8)
    g *= 1.0 + 1.6 / (1.0 + (2400.0 / f) ** 2)
    g *= 1.0 + 0.9 / (1.0 + (9000.0 / f) ** 2)
    return np.fft.irfft(X * g, x.shape[1], axis=1)


def mixdown(song, gains, sends, loop=True, master_gain=1.0):
    ir = make_ir()
    dry = np.zeros((2, song.N))
    send = np.zeros((2, song.N))
    for name, buf in song.stems.items():
        g = gains.get(name, 1.0)
        dry += buf * g
        send += buf * g * sends.get(name, 0.25)
    wet = np.stack([convolve(send[0], ir[0]), convolve(send[1], ir[1])])
    mix = dry + wet * 0.9
    mix = master_eq(mix)
    # gentle glue: slow RMS leveler then soft clip
    mix *= master_gain
    peak_ref = np.percentile(np.abs(mix), 99.7) + 1e-9
    mix = np.tanh(mix / peak_ref * 0.9) * 0.95
    if loop:
        L = song.loop_len
        tail = mix[:, L:]
        out = mix[:, :L].copy()
        out[:, : tail.shape[1]] += tail
        mix = out
    mix /= np.max(np.abs(mix)) + 1e-9
    return mix * 0.89  # ~ -1 dBFS


def write_wav(path, stereo):
    data = (np.clip(stereo.T, -1, 1) * 32767).astype(np.int16)
    with wave.open(path, 'wb') as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(data.tobytes())


# ------------------------------------------------------------------------------------------
# Reusable parts
# ------------------------------------------------------------------------------------------
def choir_chord(song, bar, name, bars=1.0, octave=3, vol=1.0, high=False, attack=0.5):
    notes = chord_notes(name, octave)
    voicing = [notes[0], notes[1] + 12, notes[2], notes[0] + 12]
    if high:
        voicing += [notes[1] + 24, notes[2] + 12]
    for i, m in enumerate(voicing):
        song.add('choir', song.at(bar), choir(m, song.bar * bars, attack=attack),
                 pan=(-0.5 + i / max(1, len(voicing) - 1)) * 0.8, gain=0.16 * vol)


def strings_pad(song, bar, name, bars=1.0, vol=1.0):
    notes = chord_notes(name, 3)
    for i, m in enumerate((notes[0] - 12, notes[0], notes[1], notes[2])):
        song.add('strpad', song.at(bar), strings_sustain(m, song.bar * bars), pan=-0.6 + i * 0.4, gain=0.12 * vol)


def bass_note(song, bar, name, bars=1.0, vol=1.0):
    root = chord_notes(name, 1)[0]
    if root < n('C2') - 2:
        root += 12
    song.add('bass', song.at(bar), sub_bass(root, song.bar * bars), gain=0.55 * vol)


def ostinato(song, bar, name, sixteenths=True, vol=1.0, octave=3, pattern=None):
    notes = chord_notes(name, octave)
    seq = pattern or [0, 0, 2, 0, 1, 0, 2, 3]
    step = 0.25 if sixteenths else 0.5
    steps = int(4 / step)
    pool = [notes[0], notes[1], notes[2], notes[0] + 12]
    for s in range(steps):
        m = pool[seq[s % len(seq)]]
        accent = 1.0 if s % (4 if sixteenths else 2) == 0 else 0.7
        song.add('ostinato', song.at(bar, s * step), strings_spiccato(m, song.spb * step * 0.9),
                 pan=-0.35 if s % 2 else 0.35, gain=0.2 * vol * accent)
        song.add('ostinato', song.at(bar, s * step), strings_spiccato(m - 12, song.spb * step * 0.9),
                 pan=0.0, gain=0.11 * vol * accent)


def celesta_arp(song, bar, name, vol=1.0, octave=5):
    notes = chord_notes(name, octave)
    seq = [0, 1, 2, 3, 2, 1, 0, 2]
    pool = [notes[0], notes[1], notes[2], notes[0] + 12]
    for s in range(8):
        song.add('celesta', song.at(bar, s * 0.5), celesta(pool[seq[s]]), pan=0.5 - s * 0.12, gain=0.17 * vol)


def layer(*sigs):
    """Sum signals of different lengths."""
    out = np.zeros(max(len(x) for x in sigs))
    for x in sigs:
        out[: len(x)] += x
    return out


def melody(song, stem, bar0, phrase, inst, vol=1.0, pan=0.0, transpose=0):
    for bar_off, events in enumerate(phrase):
        for note, beat, dur in events:
            m = n(note) + transpose
            song.add(stem, song.at(bar0 + bar_off, beat), inst(m, dur * song.spb), pan=pan, gain=vol)


PHRASE_A = [  # 8 bars over Dm Bb F C Dm Bb Gm A
    [('D5', 0, 1.5), ('E5', 1.5, 0.5), ('F5', 2, 1), ('A5', 3, 1)],
    [('G5', 0, 2), ('F5', 2, 1), ('D5', 3, 1)],
    [('C5', 0, 1.5), ('D5', 1.5, 0.5), ('F5', 2, 2)],
    [('E5', 0, 1), ('G5', 1, 1), ('E5', 2, 1), ('C5', 3, 1)],
    [('D5', 0, 1.5), ('E5', 1.5, 0.5), ('F5', 2, 1), ('A5', 3, 1)],
    [('Bb5', 0, 2), ('A5', 2, 1), ('G5', 3, 1)],
    [('A5', 0, 1), ('G5', 1, 1), ('F5', 2, 1), ('E5', 3, 1)],
    [('C#5', 0, 1), ('E5', 1, 1), ('A5', 2, 2)],
]

PHRASE_B = [  # 8 bars over Dm Bb C A Dm Bb Gm A (heroic, syncopated)
    [('A4', 0, 0.75), ('D5', 0.75, 0.75), ('E5', 1.5, 0.5), ('F5', 2, 2)],
    [('F5', 0, 0.75), ('D5', 0.75, 0.75), ('F5', 1.5, 0.5), ('Bb5', 2, 2)],
    [('A5', 0, 0.75), ('G5', 0.75, 0.75), ('E5', 1.5, 0.5), ('C5', 2, 2)],
    [('C#5', 0, 1.5), ('E5', 1.5, 0.5), ('A5', 2, 2)],
    [('A5', 0, 0.75), ('D6', 0.75, 0.75), ('C6', 1.5, 0.5), ('A5', 2, 2)],
    [('Bb5', 0, 0.75), ('A5', 0.75, 0.75), ('G5', 1.5, 0.5), ('F5', 2, 2)],
    [('G5', 0, 1), ('A5', 1, 1), ('Bb5', 2, 1), ('D6', 3, 1)],
    [('C#6', 0, 2), ('E6', 2, 2)],
]

PHRASE_C = [  # 8 bars over Dm C Bb A Dm Eb F A (Supernova)
    [('D6', 0, 1), ('A5', 1, 0.5), ('D6', 1.5, 0.5), ('F6', 2, 2)],
    [('E6', 0, 1), ('C6', 1, 0.5), ('E6', 1.5, 0.5), ('G6', 2, 2)],
    [('F6', 0, 1.5), ('D6', 1.5, 0.5), ('Bb5', 2, 2)],
    [('A5', 0, 1), ('C#6', 1, 1), ('E6', 2, 2)],
    [('F6', 0, 1), ('E6', 1, 0.5), ('D6', 1.5, 0.5), ('A6', 2, 2)],
    [('G6', 0, 1.5), ('F6', 1.5, 0.5), ('Eb6', 2, 2)],
    [('F6', 0, 1), ('G6', 1, 1), ('A6', 2, 1), ('C7', 3, 1)],
    [('A6', 0, 4)],
]


# ------------------------------------------------------------------------------------------
# Tracks
# ------------------------------------------------------------------------------------------
def phase1():
    prog = ['Dm', 'Bb', 'F', 'C', 'Dm', 'Bb', 'Gm', 'A']
    s = Song(92, 24)
    for bar in range(24):
        c = prog[bar % 8]
        cyc = bar // 8
        choir_chord(s, bar, c, vol=0.7 + 0.25 * cyc, high=cyc == 2, attack=0.7 if cyc == 0 else 0.4)
        bass_note(s, bar, c, vol=0.8 if cyc == 0 else 1.0)
        celesta_arp(s, bar, c, vol=1.0 if cyc < 2 else 0.6)
        if bar % 2 == 0:
            s.add('bells', s.at(bar), bell(chord_notes(c, 4)[0]), pan=-0.2, gain=0.55)
        # timpani heartbeat
        root = chord_notes(c, 2)[0]
        s.add('timp', s.at(bar), timpani(root, vel=0.8 + 0.2 * cyc), gain=0.6)
        if cyc >= 1:
            ostinato(s, bar, c, sixteenths=False, vol=0.8 + 0.2 * (cyc - 1))
            strings_pad(s, bar, c, vol=0.8)
            for beat in (0, 2.5, 3):
                s.add('taiko', s.at(bar, beat), taiko(vel=0.9 if beat == 0 else 0.6), gain=0.5 + 0.2 * (cyc - 1))
        if cyc == 2:
            s.add('taiko', s.at(bar, 1.5), taiko(vel=0.5, tune=1.3), gain=0.6)
            s.add('snare', s.at(bar, 1), snare(0.6), gain=0.35, pan=0.2)
            s.add('snare', s.at(bar, 3), snare(0.8), gain=0.35, pan=0.2)
            if bar % 2 == 1:
                s.add('timp', s.at(bar, 3.5), timpani(chord_notes(c, 2)[0], vel=0.6), gain=0.5)
    melody(s, 'celesta_mel', 8, PHRASE_A, lambda m, d: layer(bell(m, 3.0) * 0.8, celesta(m) * 0.6), vol=0.55, pan=0.25)
    melody(s, 'brass', 16, PHRASE_A, lambda m, d: brass(m - 12, d, attack=0.09), vol=0.5, pan=-0.1)
    melody(s, 'brass', 16, PHRASE_A, lambda m, d: brass(m - 24, d, attack=0.12), vol=0.3, pan=0.2)
    s.add('fx', s.at(8), crash(0.7), gain=0.5)
    s.add('fx', s.at(16), crash(1.0), gain=0.6)
    s.add('fx', s.at(16), boom(), gain=0.5)
    s.add('fx', s.at(15), swell(s.bar), gain=0.7)
    s.add('fx', s.at(23), swell(s.bar), gain=0.6)
    return s


def phase2():
    prog = ['Dm', 'Bb', 'C', 'A', 'Dm', 'Bb', 'Gm', 'A']
    s = Song(120, 32)
    for bar in range(32):
        c = prog[bar % 8]
        cyc = bar // 8
        breakdown = cyc == 2
        bass_note(s, bar, c)
        ostinato(s, bar, c, sixteenths=True, vol=0.75 if breakdown else 1.0)
        choir_chord(s, bar, c, vol=0.9 if not breakdown else 1.1, high=cyc == 3, attack=0.25)
        if not breakdown:
            strings_pad(s, bar, c, vol=0.7)
            # taiko groove (1, 1.75, 2.5, 3, 3.75 + toms)
            for beat, vel, tune in ((0, 1.0, 1.0), (0.75, 0.55, 1.0), (1.5, 0.7, 1.25), (2, 0.9, 1.0),
                                    (2.75, 0.55, 1.25), (3.5, 0.75, 1.0)):
                s.add('taiko', s.at(bar, beat), taiko(vel, tune=tune), gain=0.75, pan=(tune - 1.1) * 2)
            s.add('snare', s.at(bar, 1), snare(0.8), gain=0.45, pan=0.15)
            s.add('snare', s.at(bar, 3), snare(1.0), gain=0.45, pan=0.15)
            for h in range(8):
                s.add('hat', s.at(bar, h * 0.5 + 0.25), hat(0.8), gain=0.5, pan=0.4)
            # brass stabs on the off-beats
            for beat in (1.5, 3.5):
                for m in chord_notes(c, 3):
                    s.add('brass_stab', s.at(bar, beat), brass(m, s.spb * 0.35, attack=0.02, release=0.12), gain=0.22)
        else:
            # breakdown: tom build in the last two bars of the cycle
            if bar % 8 >= 6:
                hits = 8 if bar % 8 == 6 else 16
                for h in range(hits):
                    s.add('taiko', s.at(bar, h * 4.0 / hits), taiko(0.4 + 0.6 * h / hits, tune=1.2), gain=0.6)
        if bar % 4 == 0:
            s.add('timp', s.at(bar), timpani(chord_notes(c, 2)[0]), gain=0.7)
            s.add('bells', s.at(bar), bell(chord_notes(c, 5)[0]), gain=0.4, pan=0.3)
        if bar % 8 == 0:
            s.add('fx', s.at(bar), crash(1.0), gain=0.55)
            s.add('fx', s.at(bar), boom(), gain=0.45)
        if bar % 8 == 7:
            s.add('fx', s.at(bar), swell(s.bar), gain=0.7)
    # themes
    melody(s, 'brass', 8, PHRASE_B, lambda m, d: brass(m - 12, d), vol=0.55, pan=-0.15)
    melody(s, 'brass', 8, PHRASE_B, lambda m, d: brass(m - 24, d), vol=0.35, pan=0.15)
    melody(s, 'celesta_mel', 16, PHRASE_B, lambda m, d: layer(bell(m, 2.5) * 0.7, celesta(m) * 0.6), vol=0.5, pan=0.3)
    melody(s, 'brass', 24, PHRASE_B, lambda m, d: brass(m - 12, d), vol=0.6, pan=-0.15)
    melody(s, 'brass', 24, PHRASE_B, lambda m, d: brass(m - 24, d), vol=0.4, pan=0.15)
    melody(s, 'choir_mel', 24, PHRASE_B, lambda m, d: choir(m, d, attack=0.08, release=0.4), vol=0.22, pan=0.0)
    return s


def phase3():
    prog = ['Dm', 'C', 'Bb', 'A', 'Dm', 'Eb', 'F', 'A']
    s = Song(140, 32)
    for bar in range(32):
        c = prog[bar % 8]
        cyc = bar // 8
        bass_note(s, bar, c, vol=1.1)
        ostinato(s, bar, c, sixteenths=True, vol=1.1, pattern=[0, 3, 2, 3, 1, 3, 2, 3])
        ostinato(s, bar, c, sixteenths=True, vol=0.5, octave=4, pattern=[3, 2, 1, 2, 3, 2, 0, 2])
        choir_chord(s, bar, c, vol=1.2, high=True, attack=0.15)
        strings_pad(s, bar, c, vol=0.9)
        # double-time war drums
        for h in range(8):
            beat = h * 0.5
            vel = 1.0 if h % 2 == 0 else 0.65
            s.add('taiko', s.at(bar, beat), taiko(vel, tune=1.0 if h % 4 == 0 else 1.2), gain=0.75)
        for h in range(16):
            s.add('hat', s.at(bar, h * 0.25), hat(1.0 if h % 2 else 0.6), gain=0.45, pan=0.45)
        s.add('snare', s.at(bar, 1), snare(1.0), gain=0.5)
        s.add('snare', s.at(bar, 3), snare(1.0), gain=0.5)
        s.add('snare', s.at(bar, 3.75), snare(0.6), gain=0.35)
        # timpani roll into every 4th bar
        if bar % 4 == 3:
            for h in range(12):
                s.add('timp', s.at(bar, 2 + h / 6.0), timpani(chord_notes(c, 2)[0], dur=0.6, vel=0.3 + 0.06 * h), gain=0.5)
        if bar % 2 == 0:
            s.add('bells', s.at(bar), bell(chord_notes(c, 5)[0] + 12), gain=0.35, pan=-0.3)
        for beat in (0, 1.5, 3):
            for m in chord_notes(c, 3):
                s.add('brass_stab', s.at(bar, beat), brass(m, s.spb * 0.4, attack=0.015, release=0.12), gain=0.2)
        if bar % 8 == 0:
            s.add('fx', s.at(bar), crash(1.0), gain=0.6)
            s.add('fx', s.at(bar), boom(), gain=0.55)
        if bar % 8 == 7:
            s.add('fx', s.at(bar), swell(s.bar), gain=0.75)
    melody(s, 'brass', 0, PHRASE_C, lambda m, d: brass(m - 12, d, power=1.3), vol=0.5, pan=-0.15)
    melody(s, 'brass', 0, PHRASE_C, lambda m, d: brass(m - 24, d, power=1.3), vol=0.35, pan=0.15)
    melody(s, 'choir_mel', 8, PHRASE_C, lambda m, d: choir(m - 12, d, attack=0.06, release=0.35), vol=0.26)
    melody(s, 'celesta_mel', 16, PHRASE_C, lambda m, d: bell(m - 12, 2.0) * 0.8, vol=0.5, pan=0.3)
    melody(s, 'brass', 24, PHRASE_C, lambda m, d: brass(m - 12, d, power=1.3), vol=0.6, pan=-0.15)
    melody(s, 'brass', 24, PHRASE_C, lambda m, d: brass(m - 24, d, power=1.3), vol=0.4, pan=0.15)
    melody(s, 'choir_mel', 24, PHRASE_C, lambda m, d: choir(m - 12, d, attack=0.06, release=0.35), vol=0.3)
    return s


def victory():
    s = Song(72, 4, tail=5.0)
    seq = [('Bb', 0), ('C', 1), ('D', 2)]
    for name, bar in seq:
        bars = 1.0 if name != 'D' else 2.0
        choir_chord(s, bar, name, bars=bars, vol=1.2, high=True, attack=0.3 if bar else 0.6)
        strings_pad(s, bar, name, bars=bars, vol=1.0)
        bass_note(s, bar, name, bars=bars)
        for m in chord_notes(name, 3):
            s.add('brass', s.at(bar), brass(m, s.bar * bars * 0.95, attack=0.25, release=1.2), gain=0.25)
        s.add('timp', s.at(bar), timpani(chord_notes(name, 2)[0], vel=1.0), gain=0.7)
    s.add('fx', s.at(2), crash(1.0, dur=5.0), gain=0.6)
    s.add('fx', s.at(2), boom(5.0), gain=0.6)
    s.add('fx', s.at(1), swell(s.bar), gain=0.7)
    for i, m in enumerate(['D5', 'F#5', 'A5', 'D6', 'F#6', 'A6', 'D7']):
        s.add('celesta', s.at(2, i * 0.25), celesta(n(m), 2.5), pan=-0.6 + i * 0.2, gain=0.3)
        s.add('bells', s.at(2, i * 0.5), bell(n(m) - 12, 5.0), pan=0.6 - i * 0.2, gain=0.3)
    return s


GAINS = {'choir': 1.0, 'choir_mel': 1.0, 'strpad': 0.9, 'bass': 0.6, 'ostinato': 0.95, 'celesta': 1.0,
         'celesta_mel': 1.0, 'bells': 0.9, 'timp': 0.9, 'taiko': 0.85, 'snare': 1.0, 'hat': 0.9,
         'brass': 1.0, 'brass_stab': 0.9, 'fx': 0.75}
SENDS = {'choir': 0.55, 'choir_mel': 0.5, 'strpad': 0.45, 'bass': 0.05, 'ostinato': 0.25, 'celesta': 0.5,
         'celesta_mel': 0.55, 'bells': 0.6, 'timp': 0.3, 'taiko': 0.2, 'snare': 0.25, 'hat': 0.15,
         'brass': 0.35, 'brass_stab': 0.3, 'fx': 0.4}


def main():
    out_dir = sys.argv[1] if len(sys.argv) > 1 else '.'
    os.makedirs(out_dir, exist_ok=True)
    only = set(sys.argv[2:])
    for name, fn, loop in (('seraphim_phase1', phase1, True), ('seraphim_phase2', phase2, True),
                           ('seraphim_phase3', phase3, True), ('seraphim_victory', victory, False)):
        if only and name not in only:
            continue
        song = fn()
        mix = mixdown(song, GAINS, SENDS, loop=loop)
        if not loop:
            fade = int(1.5 * SR)
            mix[:, -fade:] *= np.linspace(1, 0, fade) ** 2
        path = os.path.join(out_dir, name + '.wav')
        write_wav(path, mix)
        print(f'{name}: {mix.shape[1] / SR:.1f}s -> {path}', flush=True)


if __name__ == '__main__':
    main()
