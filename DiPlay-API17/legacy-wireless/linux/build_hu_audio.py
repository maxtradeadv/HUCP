#!/usr/bin/env python3
"""Build Android 17 ARMv7 audio JNI libraries on Linux with Zig 0.14.1 and NDK r23c."""
from concurrent.futures import ThreadPoolExecutor
import argparse
import hashlib
import os
from pathlib import Path
import re
import runpy
import subprocess
import tarfile
import tempfile


def verify(lib, symbols):
    hdr = subprocess.check_output(['readelf', '-hndA', lib], text=True)
    syms = subprocess.check_output(['nm', '-D', '--defined-only', '-P', lib], text=True)
    if ('ELF32' not in hdr or not re.search(r'Machine:\s+ARM\b', hdr)
            or 'Shared library: [libc.so]' not in hdr or '(TEXTREL)' in hdr or '(RELR)' in hdr
            or 'soft-float ABI' not in hdr or '(HASH)' not in hdr or 'Tag_CPU_arch: v7' not in hdr
            or 'description data: 11 00 00 00' not in hdr
            or {line.split()[0] for line in syms.splitlines()} != set(symbols)):
        raise RuntimeError('Invalid API 17 ARMv7 library\n' + hdr + syms)
    print(f'{lib.name} ARMv7 API17, {len(symbols)} JNI, {lib.stat().st_size} bytes', flush=True)


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--src', type=Path, default=Path(__file__).resolve().parent)
    p.add_argument('--zig', type=Path, required=True)
    p.add_argument('--sysroot', type=Path, required=True,
                   help='Android NDK toolchains/llvm/prebuilt/linux-x86_64/sysroot')
    p.add_argument('--builtins', type=Path, required=True,
                   help='NDK r23c lib64/clang/12.0.9/lib/linux/libclang_rt.builtins-arm-android.a')
    p.add_argument('--archive', type=Path, required=True,
                   help='https://downloads.xiph.org/releases/opus/opus-1.5.2.tar.gz')
    p.add_argument('--out', type=Path, required=True)
    args = p.parse_args()
    src, out = args.src.resolve(), args.out.resolve()
    out.mkdir(parents=True, exist_ok=True)
    os.environ.setdefault('ZIG_GLOBAL_CACHE_DIR', str(out / 'zig-cache'))
    os.environ.setdefault('ZIG_LOCAL_CACHE_DIR', str(out / 'zig-local'))
    echo = runpy.run_path(str(src / 'native/call-echo/build-native.py'))
    opus = runpy.run_path(str(src / 'build_native_uplink_opus.py'))
    if hashlib.sha256(args.archive.read_bytes()).hexdigest() != opus['OPUS_SHA256']:
        p.error('libopus archive SHA-256 mismatch')
    inc = args.sysroot.resolve() / 'usr/include'
    lib = args.sysroot.resolve() / 'usr/lib/arm-linux-androideabi/17'
    triple = 'arm-linux-androideabi'

    def build(name, flags, inputs, symbols):
        dst = out / name
        with tempfile.TemporaryDirectory(dir=out) as tmp:
            exports = Path(tmp) / 'exports.map'
            exports.write_text('{ global: ' + '; '.join(sorted(symbols)) + '; local: *; };\n')
            cc = [args.zig, 'cc', '-target', 'arm-linux-android.17', '-mcpu=cortex_a9',
                  '-mfloat-abi=softfp', '-fno-vectorize', '-fno-slp-vectorize',
                  '-fPIC', '-fno-strict-aliasing', '-fno-unwind-tables', '-fno-asynchronous-unwind-tables',
                  '-isystem', inc / triple, '-isystem', inc, *flags]

            def compile_one(item):
                idx, source = item
                obj = Path(tmp) / f'{idx}.o'
                subprocess.run([*cc, '-c', source, '-o', obj], check=True)
                return obj

            # Link NDK ARM EABI builtins explicitly. Zig 0.14's default shared
            # library link includes a compiler runtime flagged as hard-float.
            with ThreadPoolExecutor(max_workers=3) as pool:
                objects = list(pool.map(compile_one, enumerate(inputs)))
            subprocess.run([args.zig, 'ld.lld', '-shared', '--gc-sections', '--no-undefined',
                            '--hash-style=sysv', '-z', 'relro', '-z', 'now', '-s', '-soname', name,
                            '--version-script', exports, lib / 'crtbegin_so.o', *objects,
                            args.builtins, '--as-needed', lib / 'libc.so', lib / 'libm.so',
                            lib / 'crtend_so.o', '-o', dst], check=True)
            verify(dst, symbols)

    build('libdiplay_call_echo.so', echo['FLAGS'],
          [echo['SPEEX'] / 'mdf.c', *echo['SUPPORT'], echo['ROOT'] / 'call_echo_jni.c'],
          echo['JNI_NAMES'])
    with tempfile.TemporaryDirectory(dir=out) as tmp:
        with tarfile.open(args.archive) as tar:
            tar.extractall(tmp, filter='data')
        root = Path(tmp) / opus['OPUS_NAME']
        files = opus['source_list']
        sources = [src / 'native/mic_opus_jni.c',
                   *files(root, 'opus_sources.mk', ['OPUS_SOURCES']),
                   *files(root, 'celt_sources.mk', ['CELT_SOURCES']),
                   *files(root, 'silk_sources.mk', ['SILK_SOURCES', 'SILK_SOURCES_FIXED'])]
        flags = ['-O2', '-fwrapv', '-fvisibility=hidden', '-ffunction-sections', '-fdata-sections',
                 '-DOPUS_BUILD', '-DFIXED_POINT=1', '-DDISABLE_FLOAT_API', '-DVAR_ARRAYS',
                 '-DPACKAGE_VERSION="1.5.2"', '-Wno-cpp']
        for part in ('.', 'include', 'celt', 'silk', 'silk/fixed'):
            flags += ['-I', root / part]
        build('libdiplay_mic_opus.so', flags, sources, opus['JNI_EXPORTS'])


if __name__ == '__main__':
    main()
