#!/usr/bin/env python3
"""Execute the real CI wrapper against isolated mock commands, never owner data."""
import os
import subprocess
import tempfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
wrapper = root / "ci/gradle-verification.sh"
workflow = (root / ".github/workflows/android-ci.yml").read_text(encoding="utf-8")
assert workflow.count("run: bash ci/gradle-verification.sh ") == 2
mock = """#!/usr/bin/env bash
n=0
[[ ! -f calls ]] || n=$(cat calls)
n=$((n+1))
echo "$n" > calls
case "$MODE" in
    recover|direct_recover) if (( n > 1 )); then exit 0; fi ;;
    always|direct_always) ;;
    lint) echo '> Task :app:lintDebug FAILED'; exit 7 ;;
    tests) echo 'There were failing tests'; exit 8 ;;
    after_task|direct_after_task) echo '> Task :app:compileDebugKotlin' ;;
    other) echo 'Plugin other was not found'; exit 9 ;;
    success) exit 0 ;;
esac
echo "Plugin [id: 'org.jetbrains.kotlin.plugin.compose', version: '2.4.20', apply: false] was not found in any of the following sources:"
if [[ "$MODE" == direct_* ]]; then
    echo "could not resolve plugin artifact 'org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.4.20'"
else
    echo "could not resolve plugin artifact 'org.jetbrains.kotlin.plugin.compose:org.jetbrains.kotlin.plugin.compose.gradle.plugin:2.4.20'"
fi
exit 42
"""
for mode, expected_rc, expected_calls in [
    ("recover", 0, 2), ("always", 42, 3), ("lint", 7, 1),
    ("tests", 8, 1), ("after_task", 42, 1), ("other", 9, 1),
    ("success", 0, 1), ("direct_recover", 0, 2),
    ("direct_always", 42, 3), ("direct_after_task", 42, 1),
]:
    with tempfile.TemporaryDirectory() as directory:
        folder = Path(directory)
        gradle = folder / "gradlew"
        gradle.write_text(mock, encoding="utf-8")
        gradle.chmod(0o700)
        sleep = folder / "sleep"
        sleep.write_text("#!/usr/bin/env bash\nexit 0\n", encoding="utf-8")
        sleep.chmod(0o700)
        result = subprocess.run(
            ["bash", str(wrapper), ":app:testDebugUnitTest"], cwd=folder,
            env={**os.environ, "MODE": mode, "PATH": str(folder) + os.pathsep + os.environ["PATH"]},
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=10,
        )
        assert result.returncode == expected_rc, (mode, result.stdout)
        assert int((folder / "calls").read_text()) == expected_calls, (mode, result.stdout)
print("PASS: 10 CI retry scenarios; real task failures never retried or suppressed")
