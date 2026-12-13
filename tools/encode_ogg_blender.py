"""
Encodes a WAV to OGG Vorbis (or WAV/PCM) with Blender's headless audio mixdown, keeping loops sample-exact.

  blender -b --factory-startup --python tools/encode_ogg_blender.py -- in.wav out.ogg OGG VORBIS 16 <samples>

<samples> is the exact length of the input in samples (48 kHz). Blender mixes down at 48 kHz on a
100 fps frame grid and always appends one extra block of `accuracy` samples (a copy of the previous
block), so with accuracy=16 a loop ends with 0.33 ms of duplicated audio: no silence, no click.
Feed it the 48 kHz WAVs from tools/compose_seraphim_music.py.
"""
import bpy, sys
argv = sys.argv[sys.argv.index('--')+1:]
src, dst, container, codec = argv[0], argv[1], argv[2], argv[3]
sc = bpy.context.scene
try:
    bpy.context.preferences.system.audio_sample_rate = 'RATE_44100'
    print('PREF RATE', bpy.context.preferences.system.audio_sample_rate)
except Exception as e:
    print('PREF FAIL', e)
sc.render.fps = 100
sc.render.fps_base = 1.0
for owner, attr in ((sc.render.ffmpeg, 'audio_mixrate'), (sc, 'audio_mixrate'), (sc.render, 'audio_mixrate')):
    if hasattr(owner, attr):
        setattr(owner, attr, 44100)
        print('SET', owner, attr)
se = sc.sequence_editor or sc.sequence_editor_create()
strips = se.strips if hasattr(se, 'strips') else se.sequences
s = strips.new_sound('m', src, 1, 1)
sc.frame_start = 1
# argv[5] = exact output length in samples (loop length). Mixdown renders frames*480 + one extra
# 'accuracy' block, so ask for one frame less and let the extra block (real audio, thanks to the
# padded source) complete the loop exactly.
if len(argv) > 5:
    sc.frame_end = int(argv[5]) // 480
else:
    sc.frame_end = s.frame_final_end - 1
r = bpy.ops.sound.mixdown(filepath=dst, check_existing=False, container=container, codec=codec,
                          format='S16', bitrate=160, accuracy=int(argv[4]) if len(argv) > 4 else 1024, split_channels=False)
print('MIXDOWN', r, s.frame_final_start, s.frame_final_end, sc.frame_end)
