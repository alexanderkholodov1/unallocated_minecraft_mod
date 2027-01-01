#!/usr/bin/env python3
"""UNALLOCATED sound synthesizer.

Every sound is generated from scratch with numpy/scipy (no samples, no vanilla
assets). Deterministic: each sound uses its own fixed RNG seed.

Usage: python tools/sounds/synth.py [path prefix ...]   (e.g. "music/")
Writes 44.1 kHz WAVs to a temp dir, converts them to OGG Vorbis with ffmpeg and
places them in src/main/resources/assets/unallocated/sounds/<path>.ogg
"""
import os
import shutil
import subprocess
import sys
import tempfile
import zlib
from pathlib import Path

import numpy as np

def _ffmpeg():
    """ffmpeg from PATH, else the binary shipped by the imageio-ffmpeg wheel (pip install imageio-ffmpeg)."""
    found = shutil.which("ffmpeg")
    if found:
        return found
    import imageio_ffmpeg
    return imageio_ffmpeg.get_ffmpeg_exe()


FFMPEG = _ffmpeg()
from scipy.io import wavfile
from scipy.signal import butter, fftconvolve, sosfilt

SR = 44100
ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "src/main/resources/assets/unallocated/sounds"

# ----------------------------------------------------------------- helpers


def rng_for(name):
    return np.random.default_rng(zlib.crc32(name.encode()) & 0xFFFFFFFF)


def tvec(dur):
    return np.arange(int(round(dur * SR))) / SR


def noise(r, n):
    return r.standard_normal(n)


def _clip_f(f):
    return float(np.clip(f, 20.0, SR / 2 - 500))


def lp(x, f, order=2):
    return sosfilt(butter(order, _clip_f(f), "low", fs=SR, output="sos"), x)


def hp(x, f, order=2):
    return sosfilt(butter(order, _clip_f(f), "high", fs=SR, output="sos"), x)


def bp(x, f, q=4.0, order=2):
    lo = _clip_f(f * (1 - 0.5 / q))
    hi = _clip_f(f * (1 + 0.5 / q))
    if hi <= lo * 1.01:
        hi = lo * 1.05
    return sosfilt(butter(order, [lo, hi], "band", fs=SR, output="sos"), x)


def sweep_bp(x, fcurve, q=4.0, chunk=512):
    """Band-pass with a time-varying centre frequency (chunked, state carried)."""
    out = np.zeros_like(x)
    zi = None
    for s in range(0, len(x), chunk):
        f = _clip_f(fcurve[min(s + chunk // 2, len(x) - 1)])
        sos = butter(2, [_clip_f(f * (1 - 0.5 / q)), _clip_f(f * (1 + 0.5 / q))],
                     "band", fs=SR, output="sos")
        if zi is None:
            zi = np.zeros((sos.shape[0], 2))
        seg, zi = sosfilt(sos, x[s:s + chunk], zi=zi)
        out[s:s + chunk] = seg
    return out


def fade(x, fin_ms=5, fout_ms=5):
    x = x.copy()
    a = int(SR * fin_ms / 1000)
    b = int(SR * fout_ms / 1000)
    if a > 0:
        x[:a] *= np.linspace(0, 1, a)
    if b > 0:
        x[-b:] *= np.linspace(1, 0, b)
    return x


def expdec(t, tau):
    return np.exp(-t / tau)


def sat(x, drive=3.0):
    return np.tanh(x * drive) / np.tanh(drive)


def bitcrush(x, bits):
    q = 2 ** (bits - 1)
    return np.round(x * q) / q


def decimate_hold(x, n):
    """Sample-rate reduction by sample-and-hold."""
    n = max(1, int(n))
    return np.repeat(x[::n], n)[:len(x)]


def phase_from_freq(f):
    return 2 * np.pi * np.cumsum(f) / SR


def smooth_noise(r, n, rate_hz):
    """Slowly varying random curve in [-1, 1] (interpolated random points)."""
    pts = max(2, int(n / SR * rate_hz) + 2)
    v = r.uniform(-1, 1, pts)
    return np.interp(np.linspace(0, pts - 1, n), np.arange(pts), v)


def reverb_ir(r, dur, tau, dark=3000):
    n = int(dur * SR)
    t = np.arange(n) / SR
    ir = noise(r, n) * np.exp(-t / tau)
    ir = lp(ir, dark)
    ir[:int(0.01 * SR)] *= np.linspace(0, 1, int(0.01 * SR))
    return ir / np.sqrt(np.sum(ir ** 2))


def reverb(x, r, dur=3.0, tau=0.8, wet=0.7, dark=3000, tail=0.0):
    ir = reverb_ir(r, dur, tau, dark)
    y = fftconvolve(x, ir)
    xd = np.pad(x, (0, len(y) - len(x)))
    return (1 - wet) * xd + wet * y * (np.std(x) / (np.std(y) + 1e-9)) * 1.5


def loop_crossfade(x, xf):
    """Make x loop seamlessly: crossfade its extra tail (len xf) into the head."""
    n = x.shape[0] - xf
    out = x[:n].copy()
    w = np.linspace(0, np.pi / 2, xf)
    fi, fo = np.sin(w), np.cos(w)
    if x.ndim == 2:
        fi, fo = fi[:, None], fo[:, None]
    out[:xf] = out[:xf] * fi + x[n:n + xf] * fo
    return out


def formant_noise(src, weights, vowels, bw_q=8.0):
    """Mix of vowel-filtered copies of src; weights: (n_vowels, n) in [0,1]."""
    out = np.zeros_like(src)
    for i, fs_ in enumerate(vowels):
        y = sum(bp(src, f, q=bw_q) * g for f, g in zip(fs_, (1.0, 0.7, 0.4)))
        out += y * weights[i]
    return out


VOWELS = {  # rough F1, F2, F3
    "a": (800, 1150, 2800), "e": (400, 1900, 2600), "i": (300, 2300, 3000),
    "o": (450, 800, 2830), "u": (325, 700, 2530),
}


def peak_norm(x, db=-1.0):
    return x / (np.max(np.abs(x)) + 1e-12) * 10 ** (db / 20)


def rms_norm(x, db=-12.0, peak_db=-1.0):
    ref = x[np.abs(x) > 1e-4] if np.any(np.abs(x) > 1e-4) else x
    g = 10 ** (db / 20) / (np.sqrt(np.mean(ref ** 2)) + 1e-12)
    y = x * g
    pk = np.max(np.abs(y))
    lim = 10 ** (peak_db / 20)
    if pk > lim:
        y *= lim / pk
    return y


def add_at(buf, snd, pos):
    i = int(pos * SR)
    if i >= len(buf):
        return
    m = min(len(snd), len(buf) - i)
    buf[i:i + m] += snd[:m]


def click(r, f, dur_ms=4, tau_ms=1.2, noise_amt=0.3):
    n = int(SR * dur_ms / 1000)
    t = np.arange(n) / SR
    e = np.exp(-t / (tau_ms / 1000))
    return (np.sin(2 * np.pi * f * t) + noise_amt * noise(r, n)) * e


def modal(t, f0, ratios, decays, amps, bend=None):
    """Sum of decaying sinusoids. bend(t) -> multiplicative pitch factor."""
    b = bend(t) if bend is not None else np.ones_like(t)
    y = np.zeros_like(t)
    for rt, dc, am in zip(ratios, decays, amps):
        y += am * np.sin(phase_from_freq(f0 * rt * b)) * np.exp(-t / dc)
    return y


# ------------------------------------------------------------------ sounds
SOUNDS = {}  # path -> (function, kind)  kind: 'peak' or 'rms'


def sound(path, kind="rms"):
    def deco(fn):
        SOUNDS[path] = (fn, kind)
        return fn
    return deco


@sound("ambient/drone", "stereo")
def drone(r):
    dur, xf = 40.0, 4.0
    n = int((dur + xf) * SR)
    t = np.arange(n) / SR
    chans = []
    for side in range(2):
        # mains hum, 50 Hz + harmonics, frequency wobbles slightly
        wob = 1 + 0.004 * smooth_noise(r, n, 0.4)
        hum = np.zeros(n)
        for k, a in zip(range(1, 8), (1.0, 0.5, 0.45, 0.2, 0.25, 0.1, 0.08)):
            hum += a * np.sin(phase_from_freq(50 * k * wob) + r.uniform(0, 6.28))
        hum *= 0.5 * (1 + 0.15 * smooth_noise(r, n, 0.3))
        # two detuned pads that beat slowly (side offsets widen the stereo image)
        pad = np.zeros(n)
        for f in (55.0 + 0.11 * side, 55.37 + 0.07 * side, 110.2 - 0.1 * side):
            ph = phase_from_freq(f * np.ones(n))
            saw = ((ph / (2 * np.pi)) % 1) * 2 - 1
            pad += 0.5 * lp(saw, 220) + 0.7 * np.sin(ph)
        pad *= 0.35 * (1 + 0.3 * np.sin(2 * np.pi * 0.07 * t + side))
        # slow filtered-noise air
        air = lp(noise(r, n), 600)
        air = lp(air, 250) * (0.5 + 0.5 * (smooth_noise(r, n, 0.12) * 0.5 + 0.5))
        air *= 2.2
        hiss = bp(noise(r, n), 5200, 2) * 0.02 * (0.5 + 0.5 * np.sin(2 * np.pi * 0.05 * t))
        chans.append(hum * 0.55 + pad * 0.7 + air * 0.9 + hiss)
    st = np.stack(chans, axis=1)
    # No data chirps in the bed: the owner found looping beeps tiring and meaningless. Beeps now play only as
    # scripted glitch cues (fx/glitch_*), when something happens.
    st = loop_crossfade(st, int(xf * SR))
    return st


def _vibrate(r, f0, extras, B, dur=2.6, bowed=0.5):
    t = tvec(dur)
    ks = np.arange(1, 9)
    ratios = list(ks * np.sqrt(1 + B * ks ** 2)) + list(extras)
    decays = [2.2 / (1 + 0.55 * i) for i in range(len(ks))] + [0.9, 0.6][:len(extras)]
    amps = [1.0 / (1 + 0.45 * i) for i in range(len(ks))] + [0.25, 0.18][:len(extras)]

    def bend(tt):
        return 1 - 0.035 * (1 - np.exp(-tt / 0.5)) + 0.01 * np.exp(-tt / 0.03)

    y = modal(t, f0, ratios, decays, amps, bend)
    y *= 1 - np.exp(-t / 0.002)  # pluck attack
    # scraped / bowed noise
    sc = bp(noise(r, len(t)), f0 * 3.1, q=2.5) * (np.exp(-t / 0.25) * (1 - np.exp(-t / 0.04)))
    sc += 0.3 * hp(noise(r, len(t)), 3000) * expdec(t, 0.04)
    y = y / np.max(np.abs(y)) + bowed * sc / (np.max(np.abs(sc)) + 1e-9) * 0.6
    return fade(lp(y, 5000), 3, 120)


@sound("thread/vibrate_1")
def vibrate_1(r):
    return _vibrate(r, 146.8, [2.76, 5.4], 0.004)


@sound("thread/vibrate_2")
def vibrate_2(r):
    return _vibrate(r, 207.6, [3.13, 6.1], 0.009, dur=2.4, bowed=0.7)


@sound("thread/vibrate_3")
def vibrate_3(r):
    return _vibrate(r, 110.0, [2.41, 4.7], 0.002, dur=3.0, bowed=0.4)


@sound("thread/chime")
def chime(r):
    t = tvec(2.0)
    y = np.zeros_like(t)
    for fc, a in ((1318.5, 1.0), (1325.9, 0.8), (1976.0, 0.4), (2791.0, 0.25)):
        idx = 3.0 * np.exp(-t / 0.5)
        y += a * np.sin(2 * np.pi * fc * t + idx * np.sin(2 * np.pi * fc * 3.51 * t))
    y *= (1 - np.exp(-t / 0.03)) * np.exp(-t / 0.55)
    y = hp(y, 500)
    return fade(y, 10, 100)


@sound("thread/snap")
def snap(r):
    t = tvec(1.0)
    n = len(t)
    tr = hp(noise(r, n), 2500) * expdec(t, 0.004)
    tr += 0.8 * np.sin(2 * np.pi * 180 * t) * expdec(t, 0.006)
    f = 1100 * np.exp(-t / 0.05) + 380
    tw = np.sin(phase_from_freq(f)) * expdec(t, 0.09) * 0.6
    tw += 0.3 * np.sin(phase_from_freq(f * 2.76)) * expdec(t, 0.04)
    y = tr + tw
    return fade(y, 0.2 and 5, 80)


@sound("fx/breath")
def breath(r):
    dur = 1.2
    n = int(dur * SR)
    t = np.arange(n) / SR
    te = 1.0
    x = noise(r, n)
    fc = 250 + 2600 * np.clip(t / te, 0, 1) ** 1.5
    y = sweep_bp(x, fc, q=1.2) + 0.3 * lp(x, 400)
    # reversed-decay swell: grows then cuts off
    env = np.where(t < te, (t / te) ** 2.2, 0)
    y *= env
    y = fade(y, 20, 5)
    th = np.sin(2 * np.pi * 42 * np.clip(t - te, 0, None) * (1 - 0.5 * (t - te)))
    th *= (t >= te) * expdec(np.clip(t - te, 0, None), 0.06) * 2.5 * np.max(np.abs(y)) * 2
    th = fade(th, 3, 5)
    return y + th


def _glitch_base(r, n, kind):
    t = np.arange(n) / SR
    if kind == "beep":
        gate = (np.floor(t * 55) % 2 == 0) | (np.floor(t * 23) % 3 == 0)
        return np.sign(np.sin(2 * np.pi * 1750 * t)) * 0.5 * gate + 0.15 * noise(r, n) * gate
    if kind == "noise":
        return noise(r, n) * 0.4 * (np.floor(t * 40) % 2 == 0)
    f = 300 + 1500 * (np.floor(t * 30) % 5) / 5
    return np.sin(phase_from_freq(f)) * 0.6 + 0.3 * np.sign(np.sin(phase_from_freq(f * 0.5)))


def _stutter(x, r, seg_ms, reps_range=(3, 8)):
    out = []
    pos = 0
    seg = int(seg_ms / 1000 * SR)
    while pos < len(x):
        s = max(40, int(seg * r.uniform(0.4, 1.6)))
        chunk = x[pos:pos + s]
        for _ in range(int(r.integers(*reps_range))):
            out.append(chunk)
        pos += s + int(r.integers(0, seg))
    return np.concatenate(out)


@sound("fx/glitch_1")
def glitch_1(r):
    y = _glitch_base(r, int(0.5 * SR), "beep")
    y = bitcrush(decimate_hold(y, 6), 4)
    y = _stutter(y, r, 18, (2, 5))[:int(0.5 * SR)]
    return fade(y, 5, 20)


@sound("fx/glitch_2")
def glitch_2(r):
    y = _glitch_base(r, int(0.7 * SR), "noise")
    y += _glitch_base(r, int(0.7 * SR), "tone") * 0.5
    y = decimate_hold(bitcrush(y, 3), 11)
    y = _stutter(y, r, 30, (2, 4))[:int(0.7 * SR)]
    y *= (np.arange(len(y)) / SR % 0.09 < 0.06)
    return fade(y, 5, 30)


@sound("fx/glitch_3")
def glitch_3(r):
    n = int(0.4 * SR)
    t = np.arange(n) / SR
    y = np.sin(phase_from_freq(2400 * np.exp(-t * 6)) ) + 0.5 * noise(r, n)
    y = bitcrush(decimate_hold(y, 3), 5)
    y = np.concatenate([y[:int(.03 * SR)]] * 4 + [y[int(.05 * SR):int(.09 * SR)]] * 3 + [y[:int(.12 * SR)]])
    y = hp(y, 600)
    return fade(y, 5, 25)


@sound("screamer/impact", "peak")
def impact(r):
    n = int(1.3 * SR)
    t = np.arange(n) / SR
    bn = noise(r, n) * expdec(t, 0.05)
    sub = np.sin(phase_from_freq(32 + 90 * np.exp(-t / 0.08))) * expdec(t, 0.35) * 1.6
    fcar = 1500 * np.exp(-t / 0.35) + 250
    fm = np.sin(phase_from_freq(fcar * 1.414))
    scr = np.sin(phase_from_freq(fcar) + 9 * fm * np.exp(-t / 0.5))
    scr += np.sin(phase_from_freq(fcar * 1.013) + 6 * fm)
    scr *= expdec(t, 0.3) * 0.7
    y = sat(bn * 1.2 + sub + scr, 3.5)
    y[:] = y
    y = y * np.where(t > 1.1, np.clip(1 - (t - 1.1) / 0.2, 0, 1), 1)
    return y


@sound("screamer/shriek", "peak")
def shriek(r):
    dur = 1.6
    n = int(dur * SR)
    t = np.arange(n) / SR
    glide = 500 + 1500 * np.clip(t / 1.1, 0, 1) ** 1.5
    crack = t > 1.15
    glide = np.where(crack, 1900 * np.exp(-(t - 1.15) * 3) + 200 * r.uniform(0.5, 1.5, n)[0], glide)
    vib = 1 + 0.04 * np.sin(2 * np.pi * 7 * t) + 0.02 * np.sin(2 * np.pi * 13 * t)
    f = glide * vib
    src = np.zeros(n)
    for d in (1.0, 1.007, 0.993, 2.01):
        ph = phase_from_freq(f * d / 2)
        src += ((ph / (2 * np.pi)) % 1) * 2 - 1
    src += 0.5 * noise(r, n)
    # formants morph a -> i -> a
    w_a = 0.5 + 0.5 * np.cos(2 * np.pi * 2.2 * t)
    y = formant_noise(src, [w_a, 1 - w_a], [VOWELS["a"], VOWELS["i"]], bw_q=6)
    y = sat(y / (np.max(np.abs(y)) + 1e-9), 6)
    y += 0.3 * hp(noise(r, n), 3500) * (crack * expdec(np.clip(t - 1.15, 0, None), 0.1))
    env = np.minimum(1, t / 0.004) * np.where(t < 1.15, 1, expdec(np.clip(t - 1.15, 0, None), 0.12))
    return y * env


def _clicks(r, dur, n_events, resonant, base=(1800, 6000)):
    buf = np.zeros(int(dur * SR))
    pos = 0.01
    for _ in range(n_events):
        burst = int(r.integers(1, 4))
        for _b in range(burst):
            c = click(r, r.uniform(*base), dur_ms=r.uniform(3, 8),
                      tau_ms=r.uniform(0.6, 2.5) if resonant else 0.5)
            add_at(buf, c * r.uniform(0.4, 1.0), pos)
            pos += r.uniform(0.004, 0.012)
        pos += r.uniform(0.02, 0.09) * (1 + r.integers(0, 3))
        if pos > dur - 0.03:
            break
    return buf


@sound("reclaimer/click_1")
def click_1(r):
    return fade(_clicks(r, 0.45, 12, True), 2, 30)


@sound("reclaimer/click_2")
def click_2(r):
    y = _clicks(r, 0.9, 18, False, (900, 3500))
    return fade(bp(y, 2500, 0.7), 2, 40)


@sound("reclaimer/click_3")
def click_3(r):
    y = _clicks(r, 0.3, 8, True, (3000, 7000))
    return fade(y, 2, 20)


@sound("reclaimer/click_4")
def click_4(r):
    y = _clicks(r, 1.0, 26, True, (700, 5000))
    # hard-drive seek whirr under the clicks
    t = tvec(1.0)
    y += 0.25 * np.sin(phase_from_freq(180 + 700 * np.abs(np.sin(2 * np.pi * 3 * t)))) * np.hanning(len(t))
    return fade(y, 2, 60)


def _step(r, f0, click_f):
    t = tvec(0.55)
    n = len(t)
    thud = np.sin(phase_from_freq(f0 * (1 + 0.6 * np.exp(-t / 0.05)))) * expdec(t, 0.09)
    thud += 0.5 * lp(noise(r, n), 250) * expdec(t, 0.04)
    bony = np.zeros(n)
    for dly, fr, a in ((0.002, click_f, 0.7), (0.014, click_f * 1.7, 0.5)):
        add_at(bony, click(r, fr, 8, 1.5, 0.5) * a, dly)
    deb = np.zeros(n)
    for _ in range(int(r.integers(5, 10))):
        add_at(deb, click(r, r.uniform(3000, 7500), 3, 0.5, 0.6) * r.uniform(0.05, 0.2), r.uniform(0.06, 0.45))
    y = thud * 1.3 + bony * 0.5 + deb
    return fade(y, 2, 60)


@sound("reclaimer/step_1")
def step_1(r):
    return _step(r, 55, 1700)


@sound("reclaimer/step_2")
def step_2(r):
    return _step(r, 48, 2300)


@sound("reclaimer/step_3")
def step_3(r):
    return _step(r, 62, 1400)


@sound("reclaimer/breath")
def r_breath(r):
    dur, xf = 4.0, 0.4
    n = int((dur + xf) * SR)
    t = np.arange(n) / SR
    cyc = (t % dur) / dur  # one breath per loop
    inh = np.where(cyc < 0.45, np.abs(np.sin(np.pi * cyc / 0.45)) ** 1.5, 0)
    exh = np.where((cyc >= 0.5) & (cyc < 0.95), np.abs(np.sin(np.pi * (cyc - 0.5) / 0.45)) ** 1.5, 0)
    x = noise(r, n)
    fc = 500 + 700 * inh - 300 * exh + 250 * np.sin(2 * np.pi * 1.1 * t)
    y = sweep_bp(x, fc, q=2.5) + 0.6 * sweep_bp(x, fc * 2.3, q=3)
    y *= (0.15 + 0.85 * np.maximum(inh, exh * 0.8))
    wet = lp(noise(r, n), 1200) * (0.5 + 0.5 * np.sin(2 * np.pi * 9 * t + 2 * np.sin(2 * np.pi * 0.5 * t))) ** 3
    y += 0.5 * wet * np.maximum(inh, exh) * 0.8
    whine = np.sin(phase_from_freq(310 + 120 * (inh + exh))) * 0.05 * (0.3 + inh + exh)
    y = y / np.max(np.abs(y)) + whine
    return loop_crossfade(y, int(xf * SR))


@sound("reclaimer/roar", "peak")
def roar(r):
    dur = 2.5
    n = int(dur * SR)
    t = np.arange(n) / SR
    body = 2.0
    glide = 700 * np.exp(-t / 0.9) + 90
    vib = 1 + 0.03 * np.sin(2 * np.pi * 8 * t)
    layers = np.zeros(n)
    for d, a in ((1.0, 1.0), (0.5, 0.8), (1.5, 0.4), (1.004, 0.7)):
        ph = phase_from_freq(glide * d * vib)
        layers += a * (((ph / (2 * np.pi)) % 1) * 2 - 1)
    layers += 0.7 * noise(r, n) * (0.4 + 0.6 * np.sin(2 * np.pi * 30 * t) ** 2)
    w = 0.5 + 0.5 * np.sin(2 * np.pi * 1.3 * t)
    y = formant_noise(layers, [w, 1 - w], [VOWELS["a"], VOWELS["o"]], bw_q=5)
    y += 0.3 * lp(layers, 400)
    y = sat(y / (np.max(np.abs(y)) + 1e-9), 5)
    env = np.minimum(1, t / 0.02) * np.where(t < body, 1, 0)
    env *= np.where(t < 0.15, 1, 1)  # sustained
    env *= np.clip((body - t) / 0.2, 0, 1) * (1 if True else 0)
    y *= env
    # digital stutter tail
    s0 = int(1.6 * SR)
    seg = y[s0:s0 + int(0.045 * SR)]
    st = np.concatenate([seg] * 4 + [seg[:len(seg) // 2]] * 3 + [seg[:len(seg) // 4]] * 4)
    st = bitcrush(decimate_hold(st, 4), 5)
    st *= np.linspace(1, 0.5, len(st))
    y[s0:] = 0
    m = min(len(st), n - s0)
    y[s0:s0 + m] = st[:m]
    return fade(y, 3, 5)


def _whisper(r, seed_syl, dur=2.0):
    n = int(dur * SR)
    t = np.arange(n) / SR
    src = noise(r, n)
    keys = list(VOWELS)
    # fast-changing vowel weights
    ws = []
    for _ in keys:
        c = smooth_noise(r, n, 14) * 0.5 + 0.5
        ws.append(c ** 3)
    tot = sum(ws) + 1e-9
    ws = [w / tot for w in ws]
    y = formant_noise(src, ws, [VOWELS[k] for k in keys], bw_q=7)
    # syllable rhythm
    srate = seed_syl
    ph = np.cumsum(srate * (1 + 0.5 * smooth_noise(r, n, 3))) / SR
    am = np.abs(np.sin(np.pi * ph)) ** 1.5
    am *= 0.5 + 0.5 * (smooth_noise(r, n, 5) * 0.5 + 0.5)
    y = (y + 0.3 * hp(src, 4500)) * am
    y *= np.sin(np.pi * np.clip(t / dur, 0, 1)) ** 0.6
    return fade(y, 40, 80)


@sound("reclaimer/whisper_1")
def whisper_1(r):
    return _whisper(r, 4.5)


@sound("reclaimer/whisper_2")
def whisper_2(r):
    return _whisper(r, 6.0)


@sound("reclaimer/whisper_3")
def whisper_3(r):
    return _whisper(r, 3.2, 2.2)


@sound("ui/heartbeat")
def heartbeat(r):
    t = tvec(1.2)
    n = len(t)
    y = np.zeros(n)
    for pos, f, a, tau in ((0.0, 58, 1.0, 0.07), (0.27, 46, 0.7, 0.08)):
        m = int(0.4 * SR)
        tt = np.arange(m) / SR
        b = np.sin(phase_from_freq(f * (1 + 0.4 * np.exp(-tt / 0.03)))) * expdec(tt, tau)
        b *= np.minimum(1, tt / 0.008)
        add_at(y, b * a, pos)
    y = lp(y, 160, 3)
    return fade(y, 3, 100)


@sound("ui/terminal")
def terminal(r):
    t = tvec(0.15)
    n = len(t)
    y = np.sign(np.sin(2 * np.pi * 1900 * t)) * expdec(t, 0.012) * 0.4
    y += lp(noise(r, n), 5000) * expdec(t, 0.003) * 0.8
    y += np.sin(2 * np.pi * 950 * t) * expdec(t, 0.02) * 0.5
    y = lp(y, 6000)
    return fade(y, 1, 20)


# ------------------------------------------------------------------- music
# One melody of seven notes ties everything together: whole and in tune only when everybody is let go. Notes are (beat, semitones over A3, length).
THEME = [(0, 12, 3), (3, 15, 1), (4, 19, 3), (7, 17, 1), (8, 15, 2), (10, 10, 2), (12, 12, 4)]
ANSWER = [(16, 12, 3), (19, 15, 1), (20, 19, 2), (22, 22, 2), (24, 20, 3), (27, 17, 1), (28, 12, 4)]


def hz(semi):
    return 220.0 * 2 ** (semi / 12)


def note(f, dur, kind="piano", detune=0.0):
    """One struck or bowed note; dur in seconds, with its own tail."""
    n = int((dur + 2.6) * SR)
    t = np.arange(n) / SR
    f = f * (1 + detune)
    if kind == "piano":
        y = sum(a * np.sin(2 * np.pi * f * k * np.sqrt(1 + 0.0004 * k * k) * t) * np.exp(-t * (0.9 + 0.55 * k)) for k, a in ((1, 1.0), (2, 0.5), (3, 0.22), (4, 0.12), (5, 0.05)))
        y *= 1 - np.exp(-t / 0.004)
    elif kind == "box":
        y = np.sin(2 * np.pi * f * 2 * t) * np.exp(-t * 2.2) + 0.35 * np.sin(2 * np.pi * f * 5.4 * t) * np.exp(-t * 7) + 0.4 * np.sin(2 * np.pi * f * t) * np.exp(-t * 1.6)
        y *= 1 - np.exp(-t / 0.002)
    else:  # pad
        y = sum(np.sin(2 * np.pi * f * d * t + p) + 0.3 * np.sin(4 * np.pi * f * d * t + p) for d, p in ((1, 0), (1.004, 1), (0.996, 2))) / 3
        env = np.minimum(1, t / 1.2) * np.where(t < dur, 1, np.clip(1 - (t - dur) / 2.4, 0, 1))
        y *= env
    return y


def tune(length, tempo, notes, kind="piano", gain=1.0, shift=0, detune=None, r=None):
    """Notes laid out on a line of the given length; what rings past the end comes round to the beginning, so that it loops."""
    n = int(length * SR)
    buf = np.zeros(n)
    for beat, semi, held in notes:
        d = 0 if detune is None else r.uniform(-detune, detune)
        y = note(hz(semi + shift), held * 60 / tempo, kind, d) * gain
        at = int(beat * 60 / tempo * SR)
        idx = (at + np.arange(len(y))) % n
        np.add.at(buf, idx, y)
    return buf


def round_reverb(x, r, tau=1.2, wet=0.45, dark=2600):
    """Reverb whose tail comes round, for loops."""
    n = len(x)
    ir = reverb_ir(r, 4.0, tau, dark)
    y = fftconvolve(x, ir)
    out = np.zeros(n)
    for s in range(0, len(y), n):
        seg = y[s:s + n]
        out[:len(seg)] += seg
    return (1 - wet) * x + wet * out * (np.std(x) / (np.std(out) + 1e-9)) * 1.3


def wide(x, r, tau=1.2, wet=0.45, dark=2600):
    return np.stack([round_reverb(x, r, tau, wet, dark), round_reverb(x, r, tau, wet, dark)], axis=1)


def slow_noise(r, n, f):
    """Low air that loops: its own tail is crossfaded into its head."""
    xf = int(1.5 * SR)
    return loop_crossfade(lp(noise(r, n + xf), f), xf)


@sound("music/town", "music")
def m_town(r):
    # 64 beats at 64: the melody once, its answer once, and long silences.
    length = 64 * 60 / 64
    x = tune(length, 64, THEME + [(b + 12, s, h) for b, s, h in ANSWER], "piano", 0.8)
    x += tune(length, 64, [(0, -12, 14), (16, -16, 10), (28, -12, 14), (48, -14, 12)], "pad", 0.22)
    return wide(x, r, 1.6, 0.55, 2200)


@sound("music/copy", "music")
def m_copy(r):
    # The same melody as something that lost parts of it would remember it: notes missing, out of tune, held where the file is damaged.
    length = 64 * 60 / 54
    kept = [n for i, n in enumerate(THEME + [(b + 12, s, h) for b, s, h in ANSWER]) if i not in (2, 6, 9, 11)]
    x = tune(length, 54, kept, "piano", 0.8, -5, 0.022, r)
    n = len(x)
    for _ in range(9):
        s = int(r.integers(0, n - SR)); w = int(r.uniform(0.04, 0.11) * SR); k = int(r.integers(4, 9))
        x[s:s + w * k] = np.tile(x[s:s + w], k)[:len(x[s:s + w * k])]
    x = 0.75 * x + 0.25 * decimate_hold(bitcrush(np.clip(x, -1, 1), 6), 9)
    x += tune(length, 54, [(0, -24, 30), (32, -23, 28)], "pad", 0.5) + slow_noise(r, n, 160) * 0.5
    return wide(lp(x, 3800), r, 1.8, 0.5, 1700)


@sound("music/cabin", "music")
def m_cabin(r):
    length = 48 * 60 / 58
    x = tune(length, 58, [(b, s, h) for b, s, h in THEME] + [(b + 8, s, h) for b, s, h in ANSWER], "box", 0.5, -3)
    x += tune(length, 58, [(0, -15, 11), (0, -8, 11), (12, -10, 11), (12, -3, 11), (24, -12, 11), (24, -5, 11), (36, -15, 11), (36, -8, 11)], "pad", 0.3)
    return wide(lp(x, 3000), r, 1.0, 0.4, 2000)


@sound("music/talk", "music")
def m_talk(r):
    # Questions, once the order is in: the whole melody for the first time since the town, an octave down, slowly, with something breathing under it.
    length = 72 * 60 / 72
    x = tune(length, 72, [(b * 2, s, h * 2) for b, s, h in THEME] + [(36 + (b - 16) * 2, s, h * 2) for b, s, h in ANSWER], "piano", 0.6, -12)
    x += tune(length, 72, [(0, -24, 17), (18, -28, 17), (36, -22, 17), (54, -24, 17)], "pad", 0.4)
    n = len(x); t = np.arange(n) / SR
    x += slow_noise(r, n, 320) * 0.4 * (0.35 + 0.65 * np.sin(np.pi * t / 5) ** 2)
    return wide(x, r, 2.0, 0.45, 1500)


def drum(r, f=62, tau=0.16, amt=0.4):
    t = tvec(0.7)
    return np.sin(phase_from_freq(f * (1 + 1.4 * np.exp(-t / 0.025)))) * expdec(t, tau) + amt * lp(noise(r, len(t)), 900) * expdec(t, 0.03)


def beats(length, tempo, pattern, make):
    n = int(length * SR); buf = np.zeros(n); step = 60 / tempo / 2; k = 0
    while k * step < length - 1e-6:
        g = pattern[k % len(pattern)]
        if g:
            y = make(k) * g; idx = (int(k * step * SR) + np.arange(len(y))) % n; np.add.at(buf, idx, y)
        k += 1
    return buf


@sound("music/fight1", "music")
def m_fight1(r):
    # It shoots: a gallop, a string drawn tighter over every two bars and let go, and the first notes of the melody shouted very low.
    length = 64 * 60 / 138
    x = beats(length, 138, [1, 0, 0.55, 0.7, 0, 0.55, 0.9, 0], lambda k: drum(r, 60, 0.13)) * 0.95
    x += beats(length, 138, [0, 0, 0.5, 0, 0, 0, 0.5, 0.25], lambda k: bp(noise(r, int(0.09 * SR)), 2300, 1.5) * expdec(tvec(0.09), 0.02)) * 0.5
    x += beats(length, 138, [0.8, 0.45, 0.5, 0.45, 0.7, 0.45, 0.5, 0.45], lambda k: _vibrate(r, hz(-24 + [0, 0, 3, 0, 1, 0, 3, 6][k % 8]), [2.76], 0.003, 0.3, 0.7)) * 0.4
    n = len(x); two = 16 * 60 / 138
    for k in range(4):
        t = tvec(two * 0.94); up = phase_from_freq(hz(-12) * 2 ** ((t / t[-1]) ** 2 * (7 + k) / 12)); y = lp(((up / (2 * np.pi)) % 1) * 2 - 1, 1900) * (t / t[-1]) ** 2 * 0.32
        idx = (int(k * two * SR) + np.arange(len(y))) % n; np.add.at(x, idx, fade(y, 20, 15))
    x += tune(length, 69, [(b, s, h) for b, s, h in THEME[:4]] + [(16 + b, s + 1, h) for b, s, h in THEME[:4]], "pad", 0.5, -24)
    return wide(sat(x * 0.55, 1.9), r, 0.6, 0.22, 2800)


@sound("music/fight2", "music")
def m_fight2(r):
    # It pulls: strings plucked and dragged over the same pulse.
    length = 64 * 60 / 120
    x = beats(length, 120, [1, 0, 0, 0.6, 0, 0.6, 0.9, 0], lambda k: drum(r, 64)) * 0.9
    line = [0, 3, 7, 3, 5, 3, 7, 10]
    x += beats(length, 120, [0.7, 0.5, 0.6, 0.5, 0.7, 0.5, 0.6, 0.5], lambda k: _vibrate(r, hz(-12 + line[k % 8] + (1 if k // 32 % 2 else 0)), [2.76, 5.4], 0.004, 0.5, 0.8)) * 0.4
    x += tune(length, 60, [(0, -24, 7), (8, -23, 7), (16, -24, 7), (24, -19, 7)], "pad", 0.6)
    return wide(sat(x * 0.55, 1.7), r, 0.8, 0.25, 3000)


@sound("music/fight3", "music")
def m_fight3(r):
    # Nothing left to throw: the gallop is broken, a choir of itself opens and shuts like the mask, and the melody is in it, torn.
    length = 96 * 60 / 144; n = int(length * SR); t = np.arange(n) / SR
    x = beats(length, 144, [1, 0, 0, 0.8, 0, 0, 0.9, 0.5, 1, 0, 0.7, 0], lambda k: drum(r, 52, 0.2)) * 1.05
    x += beats(length, 144, [0, 0.4, 0.4, 0], lambda k: hp(noise(r, int(0.06 * SR)), 4200) * expdec(tvec(0.06), 0.014)) * 0.5
    choir = sum(np.sign(np.sin(2 * np.pi * np.round(hz(semi) * length) / length * t)) * g for semi, g in ((-24, 0.5), (-18, 0.4), (-12, 0.4), (-11, 0.35)))
    gate = 0.12 + 0.88 * np.clip(np.sin(2 * np.pi * np.round(length / 6.67) / length * t) * 3, 0, 1)
    x += lp(bp(choir, 620, 0.8), 2200) * gate * 0.5
    x += tune(length, 72, [(b, s, h) for b, s, h in THEME] + [(24 + b, s + 1, h) for b, s, h in THEME], "piano", 0.55, -12, 0.015, r)
    return wide(sat(x * 0.5, 2.0), r, 0.9, 0.3, 2600)


@sound("music/stun", "music")
def m_stun(r):
    # It is down, and a clock runs: a heart that is not one's own, slower and slower to come back, and a tick.
    length = 48.0; n = int(length * SR)
    x = beats(length, 60, [1, 0.6, 0, 0], lambda k: drum(r, 44, 0.24, 0.1)) * 1.0
    x += beats(length, 60, [0.5, 0], lambda k: np.sin(2 * np.pi * 1900 * tvec(0.05)) * expdec(tvec(0.05), 0.006)) * 0.5
    x += tune(length, 60, [(0, -24, 22), (24, -23, 22)], "pad", 0.5) + tune(length, 60, [(8, 12, 3), (32, 12, 3), (36, 15, 2)], "box", 0.3)
    return wide(x + slow_noise(r, n, 260) * 0.25, r, 1.8, 0.4, 1600)


@sound("music/fall", "music")
def m_fall(r):
    # Out of the textures. The air of a place where nothing was ever put: a wind with no top, the melody far above and backwards, and a hum that bends.
    length = 24.0; n = int(length * SR); t = np.arange(n) / SR
    air = loop_crossfade(sweep_bp(noise(r, n + SR), 420 + 260 * np.sin(2 * np.pi * np.arange(n + SR) / SR / 8) + 90 * np.sin(2 * np.pi * np.arange(n + SR) / SR / 3), 1.1), SR)
    x = air * 1.5 + slow_noise(r, n, 130) * 1.1
    x += 0.5 * np.sin(2 * np.pi * 55 * t + 2.5 * np.sin(2 * np.pi * t / 6)) + 0.22 * np.sin(2 * np.pi * 82.5 * t + 3 * np.sin(2 * np.pi * t / 4))
    back = tune(length, 40, [(b, s, h) for b, s, h in THEME], "piano", 0.9, 0)[::-1]
    return wide(lp(x, 2600) + back * 0.55, r, 3.0, 0.6, 2400)


@sound("music/complete", "music")
def m_complete(r):
    # Whole, in tune, and at last in major.
    major = {15: 16, 19: 19, 17: 18, 10: 11, 22: 23, 20: 21, 12: 12}
    length = 68 * 60 / 68
    melody = [(b, major[s], h) for b, s, h in THEME + ANSWER]
    x = tune(length, 68, melody + [(b + 32, s, h) for b, s, h in melody], "piano", 0.8)
    x += tune(length, 68, [(b + 32, s, h) for b, s, h in melody], "box", 0.25)
    chords = [(0, (-12, -8, -5)), (8, (-7, -3, 0)), (16, (-12, -8, -5)), (24, (-10, -5, -1)), (32, (-12, -8, -5)), (40, (-7, -3, 0)), (48, (-15, -8, -3)), (56, (-12, -8, -5))]
    x += tune(length, 68, [(b, s, 7) for b, c in chords for s in c], "pad", 0.2)
    return wide(x, r, 1.5, 0.45, 3200)


@sound("music/killed", "music")
def m_killed(r):
    # The melody is cut off before its last note, and somebody goes on digging.
    length = 48.0
    x = tune(length, 60, THEME[:5], "piano", 0.8, -2)
    x[int(9.4 * SR):int(12 * SR)] = 0
    pick = lambda k: bp(noise(r, int(0.16 * SR)), 1500, 1.2) * expdec(tvec(0.16), 0.03)
    n = len(x)
    for lap in (18, 26, 34, 42):
        for k in range(3):
            y = pick(k) * 0.5; idx = (int((lap + k * 0.7) * SR) + np.arange(len(y))) % n; np.add.at(x, idx, y)
    return wide(x + slow_noise(r, n, 200) * 0.12, r, 2.4, 0.5, 1500)


@sound("music/poison", "music")
def m_poison(r):
    # Its first three notes, faster, and a step higher every time, without ever arriving.
    length = 48.0; n = int(length * SR); x = np.zeros(n); at = 0.0
    while at < length - 1.6:
        up = int(at / 4) % 12
        for k, semi in enumerate((0, 3, 7)):
            for octave in (-12, 0, 12):
                g = np.exp(-((octave + up - 6) / 9.0) ** 2); y = note(hz(semi + octave + up), 0.3, "box", r.uniform(-0.01, 0.01)) * g * 0.6
                idx = (int((at + k * 0.33) * SR) + np.arange(len(y))) % n; np.add.at(x, idx, y)
        at += 1.333
    return wide(x + slow_noise(r, n, 500) * 0.1, r, 1.0, 0.35, 5000)


@sound("music/consumed", "music")
def m_consumed(r):
    length = 56 * 60 / 50
    x = tune(length, 50, THEME, "piano", 0.8, -12, 0.012, r) + tune(length, 50, [(b + 24, s, h) for b, s, h in THEME], "piano", 0.6, -13, 0.03, r)
    x += tune(length, 50, [(0, -24, 20), (24, -25, 24)], "pad", 0.5)
    return wide(lp(x, 2200), r, 2.2, 0.55, 1200)


@sound("music/arrival", "peak")
def m_arrival(r):
    t = tvec(7.0); n = len(t)
    y = np.sin(phase_from_freq(30 + 60 * np.exp(-t / 0.15))) * expdec(t, 1.6) * 1.4 + lp(noise(r, n), 700) * expdec(t, 0.3)
    for semi, d in ((-24, 1.0), (-17, 0.7), (-12, 0.7), (-11, 0.55), (-5, 0.35)):
        ph = phase_from_freq(hz(semi) * (1 + 0.004 * np.sin(2 * np.pi * 5 * t))); y += d * 0.6 * lp(((ph / (2 * np.pi)) % 1) * 2 - 1, 900) * np.minimum(1, t / 0.03) * expdec(t, 2.2)
    return fade(reverb(sat(y * 0.6, 2.2), r, 4.0, 1.4, 0.4, 2000)[:n], 2, 900)


@sound("music/found", "peak")
def m_found(r):
    # Everything tightens at once, upwards.
    t = tvec(3.2); n = len(t); y = np.zeros(n)
    for semi in (-12, -11, -5, 1, 7):
        ph = phase_from_freq(hz(semi) * 2 ** (np.clip(t / 2.6, 0, 1) ** 2 * 7 / 12)); y += lp(((ph / (2 * np.pi)) % 1) * 2 - 1, 2600)
    y *= (0.2 + 0.8 * np.clip(t / 2.6, 0, 1) ** 1.6) * (0.75 + 0.25 * np.sign(np.sin(2 * np.pi * 11 * t)))
    y += 0.9 * beats(3.2, 190, [1, 0.8], lambda k: drum(r, 54))[:n] * 2
    return fade(sat(y * 0.35, 2.0), 5, 120)


# ----------------------------------------------------- out of the textures, and the arena


@sound("fx/slip")
def slip(r):
    # A wall one leans on stops being there for an instant: a creak cut into pieces.
    t = tvec(0.55); n = len(t)
    y = sweep_bp(noise(r, n), 900 - 600 * t / t[-1], 5.0) * 1.2 + 0.6 * np.sin(phase_from_freq(180 - 90 * t / t[-1]))
    y = decimate_hold(bitcrush(np.clip(y * 0.6, -1, 1), 5), 7)
    gate = np.repeat(r.integers(0, 2, 22), n // 22 + 1)[:n]
    return fade(y * gate * expdec(t, 0.3), 2, 30)


@sound("fx/through", "peak")
def through(r):
    # The floor goes past the ears: a blow with no weight, everything sucked upwards, and then muffled.
    t = tvec(2.6); n = len(t)
    y = np.sin(phase_from_freq(150 * np.exp(-t / 0.5) + 28)) * expdec(t, 0.9) * 1.2
    y += sweep_bp(noise(r, n), 5200 * np.exp(-t / 0.35) + 160, 1.6) * np.exp(-((t - 0.25) / 0.45) ** 2) * 2.4
    tear = decimate_hold(bitcrush(np.clip(sweep_bp(noise(r, n), 2600 - 800 * t, 3.0), -1, 1), 4), 11) * expdec(t, 0.16)
    return fade(reverb(sat((y + tear) * 0.7, 2.0), r, 3.0, 1.1, 0.45, 900)[:n], 2, 500)


@sound("fx/land", "peak")
def land(r):
    # Back into a world: the air is cut off, and there is a ground.
    t = tvec(1.1); n = len(t)
    y = np.sin(phase_from_freq(44 + 90 * np.exp(-t / 0.03))) * expdec(t, 0.16) * 1.5 + lp(noise(r, n), 1400) * expdec(t, 0.05) + bp(noise(r, n), 3000, 1.0) * expdec(t, 0.14) * 0.25
    s = int(0.09 * SR); w = int(0.022 * SR); y[s:s + 5 * w] = 0.7 * np.tile(y[s:s + w], 5)
    return fade(y, 1, 200)


@sound("fx/vanish", "peak")
def vanish(r):
    # Somebody is taken from one line of a list and written on another.
    t = tvec(0.9); n = len(t)
    y = np.sign(np.sin(phase_from_freq(300 * 2 ** (np.floor(t * 26) % 9 / 3)))) * 0.35 * (t < 0.36) + sweep_bp(noise(r, n), 400 + 7000 * np.clip(t / 0.36, 0, 1) ** 2, 2.5) * (t < 0.37) * 1.3
    y += np.sin(phase_from_freq(60 + 200 * np.exp(-np.clip(t - 0.37, 0, 1) / 0.03))) * np.where(t > 0.37, np.exp(-(t - 0.37) / 0.12), 0) * 1.1
    return fade(decimate_hold(y, 3), 2, 120)


@sound("reclaimer/draw")
def r_draw(r):
    # A cord as thick as an arm, pulled back for as long as it aims: 24 ticks.
    t = tvec(1.25); n = len(t); u = t / t[-1]
    ph = phase_from_freq(58 * 2 ** (u ** 1.5 * 1.3)); y = lp(((ph / (2 * np.pi)) % 1) * 2 - 1, 1500) * u * 0.8
    creaks = np.zeros(n); at = 0.0
    while at < 1.15:
        add_at(creaks, click(r, r.uniform(700, 2400), 14, 4, 0.5) * (0.3 + at), int(at * SR)); at += 0.085 * (1.25 - at) + 0.012
    return fade(y + creaks * 1.1 + bp(noise(r, n), 900, 2.0) * u * 0.35, 20, 12)


def _shot(r, f):
    t = tvec(1.0); n = len(t)
    y = modal(t, f, [1, 2.76, 5.4, 8.9], [0.28, 0.16, 0.09, 0.05], [1, 0.6, 0.35, 0.2]) * 1.1 + np.sin(phase_from_freq(50 + 130 * np.exp(-t / 0.02))) * expdec(t, 0.09) * 1.3
    return fade(sat(y + sweep_bp(noise(r, n), 3800 * np.exp(-t / 0.4) + 500, 3.0) * np.exp(-((t - 0.12) / 0.16) ** 2) * 1.6, 1.8), 1, 200)


for _i, _f in enumerate((92, 84, 101), 1):
    sound(f"reclaimer/shot_{_i}", "peak")(lambda r, f=_f: _shot(r, f))


@sound("reclaimer/hit", "peak")
def r_hit(r):
    # A needle as long as a forearm goes into the sand, and hums.
    t = tvec(0.8); n = len(t)
    y = lp(noise(r, n), 2200) * expdec(t, 0.035) * 1.4 + np.sin(phase_from_freq(70 + 120 * np.exp(-t / 0.015))) * expdec(t, 0.07)
    return fade(y + modal(t, 210, [1, 2.4, 4.1], [0.3, 0.2, 0.1], [0.5, 0.3, 0.2]) * (1 + 0.5 * np.sin(2 * np.pi * 31 * t)) * 0.6, 1, 150)


@sound("reclaimer/open")
def r_open(r):
    # The plates of the mask slide off each other, and something behind them draws breath.
    t = tvec(1.5); n = len(t); y = np.zeros(n)
    for at in (0.0, 0.11, 0.19, 0.3, 0.46):
        add_at(y, click(r, r.uniform(500, 1300), 60, 16, 0.5) * 1.3, int(at * SR))
    y += sweep_bp(noise(r, n), 300 + 1100 * np.clip(t / 0.6, 0, 1), 4.0) * np.clip(t / 0.5, 0, 1) * np.exp(-np.clip(t - 0.6, 0, 9) / 0.4) * 1.2
    return fade(reverb(y, r, 1.2, 0.4, 0.3, 2500)[:n], 2, 250)


@sound("reclaimer/shut", "peak")
def r_shut(r):
    t = tvec(0.7); n = len(t); y = np.zeros(n)
    for at, g in ((0.0, 0.5), (0.05, 0.7), (0.1, 1.4)):
        add_at(y, click(r, r.uniform(380, 800), 110, 24, 0.6) * g, int(at * SR))
    return fade(y + np.where(t > 0.1, np.exp(-(t - 0.1) / 0.08), 0) * np.sin(2 * np.pi * 66 * t), 1, 120)


@sound("reclaimer/stun", "peak")
def r_stun(r):
    # What an arrow does in there: a scream that runs down like a machine whose plug is pulled, and the weight of it on the sand.
    t = tvec(3.4); n = len(t)
    down = np.exp(-t / 1.0); ph = phase_from_freq(620 * down * (1 + 0.05 * np.sin(2 * np.pi * 9 * t)) + 26); y = bp(((ph / (2 * np.pi)) % 1) * 2 - 1, 900, 0.6) * np.clip(1.8 - t, 0, 1) ** 0.5 * 1.6
    y = y + 0.5 * decimate_hold(bitcrush(np.clip(y, -1, 1), 4), 14)
    for at, g in ((1.55, 1.0), (1.8, 0.5)):
        add_at(y, drum(r, 40, 0.3, 0.9) * 1.9 * g, int(at * SR))
    return fade(reverb(sat(y * 0.8, 2.4), r, 2.5, 0.9, 0.3, 1800)[:n], 2, 500)


@sound("reclaimer/off", "peak")
def r_off(r):
    # Its process ends: fans, discs and the hum of the whole place run down to nothing.
    t = tvec(3.0); n = len(t); d = np.exp(-t / 0.9)
    y = sum(a * np.sin(phase_from_freq(f * d)) for f, a in ((230, 0.5), (344, 0.35), (100, 0.9), (1210, 0.12))) * np.clip(1 - t / 2.7, 0, 1) + sweep_bp(noise(r, n), 2600 * d + 80, 1.5) * np.clip(1 - t / 2.4, 0, 1) * 0.8
    add_at(y, click(r, 900, 40, 9, 0.5) * 1.6, 0)
    return fade(y, 1, 400)


@sound("reclaimer/on", "peak")
def r_on(r):
    # And somebody presses the button: a click, and it all comes up again, faster than it went down.
    t = tvec(2.2); n = len(t); u = 1 - np.exp(-t / 0.5)
    y = sum(a * np.sin(phase_from_freq(f * u)) for f, a in ((230, 0.5), (344, 0.35), (100, 0.9), (1210, 0.15))) * u + sweep_bp(noise(r, n), 2600 * u + 80, 1.5) * u * 0.8
    for at in (0.0, 0.55, 0.62, 0.74, 0.8, 0.97):
        add_at(y, click(r, r.uniform(1500, 4200), 12, 3, 0.4) * 1.2, int(at * SR))
    return fade(sat(y * 0.7, 1.6), 1, 60)


def _speaks(r, semis):
    # It has no mouth for this: cords hummed through the vowels it has heard. Never words.
    parts = []
    for semi in semis:
        t = tvec(r.uniform(0.2, 0.34)); ph = phase_from_freq(hz(semi - 24) * (1 + 0.02 * np.sin(2 * np.pi * 5.5 * t)) * 2 ** (-0.6 * t)); saw = ((ph / (2 * np.pi)) % 1) * 2 - 1
        f = r.choice([420, 560, 700, 820]); y = bp(saw, f, 3.0) * 1.6 + bp(saw, f * 2.3, 5.0) * 0.8 + bp(noise(r, len(t)), 1800, 1.0) * 0.12
        parts.append(fade(y, 25, 60))
    y = np.concatenate(parts); return fade(reverb(y, r, 1.6, 0.5, 0.35, 1600, 0.8), 5, 300)


for _i, _n in enumerate(((12, 15, 12), (19, 17, 15, 10), (15, 12)), 1):
    sound(f"reclaimer/speaks_{_i}")(lambda r, n=_n: _speaks(r, n))


# -------------------------------------------------------------------- main


ONLY = sys.argv[1:]


def to_int16(x):
    return (np.clip(x, -1, 1) * 32767).astype(np.int16)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        for path, (fn, kind) in SOUNDS.items():
            if ONLY and not any(path.startswith(o) for o in ONLY):
                continue
            r = rng_for(path)
            x = fn(r)
            if kind == "peak":
                x = peak_norm(x, -1.0)
            elif kind == "music":
                x = rms_norm(x, -19.0, -3.0)
            elif kind == "stereo":
                x = rms_norm(x, -16.0)
            else:
                x = rms_norm(x, -12.0)
            if kind not in ("peak",):
                # guarantee fade at both ends (loop files already crossfaded)
                if path not in ("ambient/drone", "reclaimer/breath") and kind != "music":
                    x = fade(x, 5, 5) if x.ndim == 1 else x
                else:
                    x = fade(x, 0, 0) if x.ndim == 1 else x
            wav = Path(tmp) / (path.replace("/", "_") + ".wav")
            dst = OUT / (path + ".ogg")
            dst.parent.mkdir(parents=True, exist_ok=True)
            # Encode, then decode and verify the Vorbis overshoot stays under
            # -1 dBFS; if not, scale down and re-encode.
            for _ in range(4):
                wavfile.write(wav, SR, to_int16(x))
                subprocess.run([FFMPEG, "-y", "-loglevel", "error", "-i", str(wav),
                                "-c:a", "libvorbis", "-q:a", "2" if kind == "music" else "5", str(dst)], check=True)
                raw = subprocess.run([FFMPEG, "-v", "error", "-i", str(dst), "-f", "f32le", "-"],
                                     capture_output=True, check=True).stdout
                pk = np.max(np.abs(np.frombuffer(raw, np.float32)))
                if pk <= 10 ** (-0.95 / 20):
                    break
                x = x * 10 ** (-1.0 / 20) / pk
            print(f"{path}: {len(x) / SR:.2f}s")


if __name__ == "__main__":
    main()
