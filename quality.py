"""Check Java style and run the game-independent tests using pinned tools."""

import argparse
import hashlib
import os
import subprocess
import sys
import tempfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent
CACHE = ROOT / "dev/tools"
MAVEN_CENTRAL = "https://repo.maven.apache.org/maven2/"
JDK = Path(os.environ["JAVA_HOME"]) / "bin" if "JAVA_HOME" in os.environ else Path()
JAVAC_FLAGS = [
    "-proc:none",
    "--release",
    "25",
    "-encoding",
    "UTF-8",
    "-Xlint:all",
    "-Werror",
]


def tool(artifact: str, checksum: str) -> Path:
    path = CACHE / Path(artifact).name
    if path.exists():
        data = path.read_bytes()
    else:
        with urllib.request.urlopen(MAVEN_CENTRAL + artifact, timeout=45) as response:
            data = response.read()
    if hashlib.sha256(data).hexdigest() != checksum:
        raise SystemExit(f"Unexpected SHA-256 for {path.name}")
    if not path.exists():
        path.write_bytes(data)
    return path


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--format", action="store_true", help="Apply formatting before running tests"
    )
    args = parser.parse_args()
    os.chdir(ROOT)
    CACHE.mkdir(parents=True, exist_ok=True)
    formatter = tool(
        "com/google/googlejavaformat/google-java-format/1.37.0/google-java-format-1.37.0-all-deps.jar",
        "834b2a0c38cb774953322a84b5ca3f2f40dd3156650b3cd44d3b744345962f7a",
    )
    mode = ["--replace"] if args.format else ["--dry-run", "--set-exit-if-changed"]
    sources = sorted(Path("src").rglob("*.java")) + sorted(Path("tests").rglob("*.java"))
    subprocess.run([JDK / "java", "-jar", formatter, "--aosp", *mode, *sources], check=True)
    junit = tool(
        "org/junit/platform/junit-platform-console-standalone/1.14.5/junit-platform-console-standalone-1.14.5.jar",
        "beab16fb1a3e7d474e5831a9d6411f31c2e6f58b3b3330e4fd6dd84a296211fb",
    )
    assertj = tool(
        "org/assertj/assertj-core/3.27.7/assertj-core-3.27.7.jar",
        "c4a445426c3c2861666863b842cc4ec7bbb1c4226fefd370b6d2fe83d6c4ff0f",
    )
    with tempfile.TemporaryDirectory(dir="dev") as classes:
        subprocess.run(
            [
                JDK / "javac",
                *JAVAC_FLAGS,
                "-cp",
                f"{junit}{os.pathsep}{assertj}",
                "-d",
                classes,
                "src/main/java/com/flarewebdesign/overworldpost/MailText.java",
                *sorted(Path("src/test/java").rglob("*.java")),
            ],
            check=True,
        )
        subprocess.run(
            [
                JDK / "java",
                "-jar",
                junit,
                "execute",
                "--class-path",
                f"{classes}{os.pathsep}{assertj}",
                "--scan-class-path",
                "--fail-if-no-tests",
                "--details=summary",
                "--disable-ansi-colors",
            ],
            check=True,
        )
    subprocess.run(
        [sys.executable, "-B", "-m", "unittest", "discover", "-s", "tests/compat", "-v"], check=True
    )


if __name__ == "__main__":
    main()
