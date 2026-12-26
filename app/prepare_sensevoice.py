"""Assemble verified offline assets at build time. No runtime model download."""
import hashlib
import os
import shutil
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path

NAME = 'sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2025-09-09'
URL = 'https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/' + NAME + '.tar.bz2'
ARCHIVE = '7305f7905bfcf77fa0b39388a313f3da35c68d971661a65475b56fb2162c8e63'
FILES = {
    'model.int8.onnx': '12ca1a2ae7ecf3e0019ef2822307ee0b5cadc9196569e379b4c4026f8205276d',
    'tokens.txt': 'f449eb28dc567533d7fa59be34e2abca8784f771850c78a47fb731a31429a1dc',
}


def verify(path, expected):
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(block)
    if digest.hexdigest() != expected:
        raise ValueError('SenseVoice digest mismatch: ' + path.name)


def prepare(root):
    target = root / 'call-zh'
    target.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=root.parent) as folder:
        tmp = Path(folder)
        if len(sys.argv) > 2:
            archive = Path(sys.argv[2])
        else:
            archive = tmp / 'model.tar.bz2'
            subprocess.run(['curl', '-fsSL', '--retry', '3', '--connect-timeout', '15',
                            '--max-time', '300', '-o', str(archive), URL], check=True)
        verify(archive, ARCHIVE)
        with tarfile.open(archive, 'r|bz2') as bundle:
            for member in bundle:
                key = Path(member.name).name
                if key not in FILES or member.name != NAME + '/' + key or not member.isfile():
                    continue
                with bundle.extractfile(member) as src, (tmp / key).open('xb') as dst:
                    shutil.copyfileobj(src, dst)
        for key, digest in FILES.items():
            verify(tmp / key, digest)
        for key in FILES:
            os.replace(tmp / key, target / key)


if __name__ == '__main__':
    prepare(Path(sys.argv[1]))
