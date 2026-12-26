"""Original non-musical stone impacts: contact noise, shell and wooden board modes."""
import math
from pathlib import Path
import random
import struct
import wave

RATE = 44100
RAW = Path(__file__).resolve().parents[1] / "KataGO_Android/app/src/main/res/raw"
# Wood resonance scale, stone brightness, contact hardness, decay, secondary contact delay (ms).
VARIANTS = [(1.00, 1.00, .85, 1.00, 3.2), (.95, .92, .68, 1.10, 4.5),
            (1.04, 1.08, 1.05, .91, 2.7), (.98, 1.04, .78, .94, 5.1),
            (1.03, .94, .92, 1.05, 3.8), (.97, 1.06, 1.00, 1.02, 2.2)]


def impact(index, wood, shell, hardness, sustain, delay_ms):
    rng = random.Random(20261226 + index)
    duration = .128 * sustain
    modes = [(369 * wood, .023, .17), (632 * wood, .016, .29), (987 * wood, .011, .23),
             (1681 * shell, .008, .26 * hardness), (2817 * shell, .005, .19 * hardness),
             (4395 * shell, .003, .13 * hardness)]
    modes = [(math.tau * f * rng.uniform(.98, 1.02), decay * sustain, gain * rng.uniform(.86, 1.14),
              rng.uniform(-.5, .5)) for f, decay, gain in modes]
    samples = []
    noise = 0.0
    for i in range(round(RATE * duration)):
        t = i / RATE
        # Low-pass contact noise avoids a sharp white-noise hiss on small speakers.
        noise = .58 * noise + .42 * rng.uniform(-1, 1)
        body = sum(gain * math.sin(freq * t + phase) * math.exp(-t / decay)
                   for freq, decay, gain, phase in modes)
        contact = .76 * hardness * noise * math.exp(-t / .0024)
        u = t - delay_ms / 1000
        if u > 0:
            contact += (.21 * noise + .08 * math.sin(1322 * math.tau * u)) * math.exp(-u / .0032) * min(1, u / .0003)
        samples.append((body + contact) * min(1, t / .00032, (duration - t) / .014))
    # Match impact energy while leaving headroom for overlapping moves.
    gain = min(.68 / max(map(abs, samples)), .072 / math.sqrt(sum(x*x for x in samples) / (RATE * .1)))
    pcm = [round(x * gain * 32767) for x in samples]
    pcm[0] = pcm[-1] = 0
    name = 'stone_place' if index == 0 else f'stone_place_{index + 1}'
    with wave.open(str(RAW / (name + '.wav')), 'wb') as output:
        output.setparams((1, 2, RATE, 0, 'NONE', 'not compressed'))
        output.writeframes(struct.pack(f'<{len(pcm)}h', *pcm))
    print(name, len(pcm), 'samples; peak', max(map(abs, pcm)))


if __name__ == '__main__':
    RAW.mkdir(parents=True, exist_ok=True)
    for index, variant in enumerate(VARIANTS):
        impact(index, *variant)
