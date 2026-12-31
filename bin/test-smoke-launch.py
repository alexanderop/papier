#!/usr/bin/env python3
"""Check the real launch command with a fake SDK; the signed release still runs on both actual emulators."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parent

class SmokeLaunchTest(unittest.TestCase):
    def test_linux_images_use_mesa_and_run_the_journey(self):
        for api in ("36", "37.2"):
            with self.subTest(api=api), tempfile.TemporaryDirectory() as raw:
                root = Path(raw)
                sdk = root / "sdk"
                bin_dir = root / "bin"
                bin_dir.mkdir()
                shutil.copy(ROOT / "smoke-apk", bin_dir)
                apk = root / "papier.apk"
                apk.touch()

                def script(path, body):
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_text("#!/bin/bash\nset -eu\n" + body)
                    path.chmod(0o755)

                script(bin_dir / "uname", 'case "$1" in -s) echo Linux;; -m) echo x86_64;; esac\n')
                script(bin_dir / "papierctl", 'printf "%s\\n" "$@" > "$JOURNEY_ARGS"\n')
                script(sdk / "cmdline-tools/latest/bin/avdmanager", 'exit 0\n')
                script(sdk / "emulator/emulator", 'printf "%s\\n" "$@" > "$EMULATOR_ARGS"\nexec sleep 60\n')
                script(sdk / "platform-tools/adb", '''
case "$*" in
  "shell getprop sys.boot_completed") if test -s "$EMULATOR_ARGS"; then echo 1; fi;;
  "shell getprop ro.product.cpu.abilist") echo x86_64,arm64-v8a;;
esac
''')
                emulator_args = root / "emulator-args"
                journey_args = root / "journey-args"
                env = dict(os.environ, PATH=f"{bin_dir}:{os.environ['PATH']}", ANDROID_HOME=str(sdk),
                           PAPIER_IMAGE_API=api, EMULATOR_ARGS=str(emulator_args), JOURNEY_ARGS=str(journey_args))
                subprocess.run(["bash", str(bin_dir / "smoke-apk"), str(apk)], env=env, check=True, timeout=20)
                args = emulator_args.read_text().splitlines()
                self.assertEqual("lavapipe", args[args.index("-gpu") + 1])
                self.assertNotIn("-Vulkan", args)
                self.assertEqual(["smoke", str(apk)], journey_args.read_text().splitlines())

if __name__ == "__main__":
    unittest.main()
