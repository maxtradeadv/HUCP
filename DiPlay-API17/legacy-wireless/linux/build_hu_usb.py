#!/usr/bin/env python3
"""Build DiPlay's original USB/lwIP library on Linux with Zig 0.14.1 + NDK r23c.

Use Python 3, JAVA_HOME, binutils, --zig for the Zig executable and --sysroot
for NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot. Use --builtins with the NDK clang ARM runtime static library.
"""
import argparse
import os
import re
import subprocess
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--src', dest='source', type=Path, default=Path(__file__).resolve().parent, help='legacy-wireless checkout')
parser.add_argument('--out', dest='output', type=Path, default=Path('build'))
parser.add_argument('--zig', type=Path, default=Path('toolchain/ziglang/zig'))
parser.add_argument('--sysroot', type=Path, default=Path('toolchain/sysroot'))
parser.add_argument('--builtins', type=Path, default=Path('toolchain/libclang_rt.builtins-arm-android.a'))
args = parser.parse_args()
out = args.output.resolve()
out.mkdir(parents=True, exist_ok=True)
os.environ.setdefault('ZIG_GLOBAL_CACHE_DIR', str(out/'zig-cache'))
os.environ.setdefault('ZIG_LOCAL_CACHE_DIR', str(out/'zig-local'))
native = args.source.resolve()/'native'
lwip = native/'lwip'
zig = args.zig.resolve()
musl = zig.parent/'lib/libc/include'
libc = args.sysroot.resolve()/'usr/lib/arm-linux-androideabi/17/libc.so'
lib = out/'libdiplayusb.so'
files = [native/name for name in ['usb.c', 'startup_usb.c', 'crypto.c',
         'monocypher/monocypher.c', 'alsa_probe.c']]
files.extend(sorted((lwip/'src/core').rglob('*.c')))
files.extend(sorted((lwip/'src/api').glob('*.c')))
files.extend([lwip/'src/netif/ethernet.c', native/'userland/sys_arch_android_api17.c',
              native/'userland/lwip_jni.c'])
jni = (Path(os.environ['JAVA_HOME'])/'include/jni.h').read_text()
(out/'jni.h').write_text(jni.replace('#include <stdio.h>', '/* No stdio needed here. */'))
# Match build.py: Bionic ABI declarations are included in native/userland.
cflags = [zig, 'cc', '-target', 'arm-linux-android.17', '-c',
    '-U__ANDROID__', '-mcpu=cortex_a9', '-mfloat-abi=softfp', '-O2', '-fno-vectorize',
    '-fno-slp-vectorize', '-fPIC', '-fvisibility=hidden', '-ffunction-sections',
    '-fdata-sections', '-fno-stack-protector',
    '-fno-unwind-tables', '-fno-asynchronous-unwind-tables', '-nostdlib',
    '-pthread', '-I', native, '-I', out, '-I', native/'userland', '-I', lwip/'src/include',
    '-I', lwip/'contrib/ports/unix/port/include', '-idirafter', musl/'arm-linux-musl',
    '-idirafter', musl/'generic-musl', '-idirafter', musl/'any-linux-any',
    '-Wno-visibility']
objects = []
for index, source in enumerate(files):
    obj = out/f'{index:03}_{source.stem}.o'
    subprocess.run([*cflags, source, '-o', obj], cwd=out, check=True)
    objects.append(obj)

# Avoid Zig's default hard-float compiler runtime on Android ARMv7.
ndklib = libc.parent
subprocess.run([zig, 'ld.lld', '-m', 'armelf_linux_eabi', '-shared', '-s', '--no-undefined',
    '-z', 'relro', '-z', 'now', '--gc-sections', '--hash-style=sysv', '--exclude-libs=ALL',
    '-soname', lib.name, ndklib/'crtbegin_so.o', *objects, args.builtins.resolve(), libc,
    ndklib/'crtend_so.o', '-o', lib], cwd=out, check=True)
elf = subprocess.check_output(['readelf', '-W', '-h', '-d', '-A', '-n', lib], text=True)
symbols = subprocess.check_output(['nm', '-D', '--defined-only', lib], text=True)
(out/'usb-elf.txt').write_text(elf + symbols)
if not all(item in elf for item in ['ELF32', 'ARM', 'soft-float ABI', 'Tag_CPU_arch: v7', 'description data: 11 00 00 00',
            'Library soname: [libdiplayusb.so]', 'Shared library: [libc.so]', '(HASH)']):
    raise SystemExit('Unexpected ELF, see usb-elf.txt')
if any(item in elf for item in ['(TEXTREL)', '(RELR)']):
    raise SystemExit('Incompatible relocation type')
expected = set()
for class_name in ('NativeIpStack', 'NativeUsb', 'NativeCrypto', 'AlsaProbe'):
    source = args.source/'src/local/headunit/diplay'/f'{class_name}.java'
    methods = re.findall(r'\bstatic\s+native\s+[\w\[\]]+\s+(\w+)\s*\(', source.read_text())
    if not methods:
        raise SystemExit(f'No native methods found in {source}')
    expected.update(f'Java_local_headunit_diplay_{class_name}_{name}' for name in methods)
expected.add('JNI_OnLoad')
exports = {line.split()[-1] for line in symbols.splitlines() if line.strip()}
if expected != exports:
    raise SystemExit('JNI export mismatch: ' + repr(expected ^ exports))
print(f'{lib} ({lib.stat().st_size} bytes), {len(exports)} verified exports')
