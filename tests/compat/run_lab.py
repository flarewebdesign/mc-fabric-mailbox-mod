"""Run both passes on a disposable world in the prepared local Fabric lab."""

import os
import subprocess
import sys
import time
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LAB = ROOT / "lab"


def check_lab() -> Path:
    """Return the single launcher after checking the disposable lab."""
    try:
        return validate_lab()
    except (OSError, UnicodeError) as error:
        raise SystemExit(f"Check the lab files in docs/testing.md ({error}).") from error


def validate_lab() -> Path:
    properties = dict(
        line.split("=", 1)
        for line in (LAB / "server.properties").read_text(encoding="utf-8").splitlines()
        if "=" in line and not line.startswith("#")
    )
    launchers = list(LAB.glob("fabric-server-mc*.jar"))
    if len(launchers) != 1 or not launchers[0].is_file():
        raise SystemExit("Keep exactly one fabric-server-mc*.jar launcher in lab/.")
    required = {
        "server-ip": "127.0.0.1",
        "server-port": "28967",
        "white-list": "true",
        "online-mode": "true",
        "enable-rcon": "false",
        "enable-query": "false",
        "management-server-enabled": "false",
    }
    if not required.items() <= properties.items() or not (LAB / "mods/qa.jar").exists():
        raise SystemExit("Expected the isolated QA lab. Run build.py --test first.")
    check_mod()
    geyser = (LAB / "config/Geyser-Fabric/config.yml").read_text(encoding="utf-8")
    addresses = [
        line.strip() for line in geyser.splitlines() if line.strip().startswith("address:")
    ]
    web = LAB / "config/bluemap/webserver.conf"
    if addresses != ["address: 127.0.0.1"]:
        raise SystemExit("Bind Geyser to loopback in the isolated lab.")
    if any("bluemap" in jar.name.lower() for jar in (LAB / "mods").glob("*.jar")):
        if "enabled: false" not in web.read_text(encoding="utf-8").splitlines():
            raise SystemExit("Disable the BlueMap web server in the isolated lab.")
    pack = "overworld-post-bedrock.mcpack"
    if (LAB / "config/Geyser-Fabric/packs" / pack).read_bytes() != (
        ROOT / "dist" / pack
    ).read_bytes():
        raise SystemExit("Copy the current Bedrock pack from dist to the lab Geyser packs folder.")
    return launchers[0]


def check_mod() -> None:
    """Ensure the world exercises the standard JAR that the lab build wrote."""
    mods = list((LAB / "mods").glob("overworld-post-*.jar"))
    if len(mods) != 1 or not mods[0].is_file() or mods[0].name.endswith("-plain.jar"):
        raise SystemExit(
            "Keep one standard Overworld Post JAR in lab/mods and rerun build.py --test."
        )
    staged = mods[0]
    built = ROOT / "dist" / staged.name
    if not built.is_file() or staged.read_bytes() != built.read_bytes():
        raise SystemExit("The lab JAR differs from dist. Rerun build.py --test before starting.")


def passed(log: str) -> bool:
    # Synthetic players can pass even when Geyser fails to bind its signaling port.
    before, done, after = log.rpartition("OVERWORLD_TEST_DONE PASS")
    if not done or "OVERWORLD_TEST_DONE FAIL" in log:
        return False
    dimensions = {
        line.rsplit("/", 1)[-1] for line in after.splitlines() if "Saving chunks for level " in line
    }
    return (
        "Bedrock mailbox pack loaded: true" in before
        and "Built-in signaling started on http://127.0.0.1:" in before
        and "Geyser shutdown successfully." in after
        and {"minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"} <= dimensions
        and "player data entries on server stop" in after
    )


def stop_lab(process: subprocess.Popen[bytes], log: Path) -> None:
    """Stop only the disposable child, keeping diagnostics if the JVM hangs."""
    if process.poll() is not None:
        return
    try:
        process.communicate(b"stop\n", timeout=60)
    except subprocess.TimeoutExpired as error:
        # Popen.__exit__ waits indefinitely if we leave the stalled child alive.
        jcmd = Path(os.environ["JAVA_HOME"]) / "bin/jcmd" if "JAVA_HOME" in os.environ else "jcmd"
        try:
            with log.with_suffix(".threads.txt").open("xb") as out:
                subprocess.run(
                    [jcmd, str(process.pid), "Thread.print"],
                    stdout=out,
                    stderr=subprocess.STDOUT,
                    timeout=10,
                    check=True,
                )
        except (OSError, subprocess.SubprocessError) as diagnostic_error:
            print(f"Could not capture JVM threads: {diagnostic_error}", file=sys.stderr)
        finally:
            if process.poll() is None:
                process.kill()
        raise SystemExit(f"Lab shutdown timed out. Inspect the logs next to {log}.") from error


def run(world: str, restart: bool) -> None:
    log = ROOT / "dev" / f"{world}-{'restart' if restart else 'fresh'}.log"
    java = Path(os.environ["JAVA_HOME"]) / "bin/java" if "JAVA_HOME" in os.environ else "java"
    args = [
        java,
        "-Xmx2304M",
        "-XX:TieredStopAtLevel=1",
        "-XX:ActiveProcessorCount=4",
        "-Djava.awt.headless=true",
        "-Dpost.isolated=true",
        f"-Dpost.restart={str(restart).lower()}",
        "-jar",
        check_lab().name,
        "nogui",
        "--world",
        world,
    ]
    creationflags = 0
    if sys.platform == "win32":
        creationflags = subprocess.CREATE_NO_WINDOW
    print(log, flush=True)
    with (
        log.open("x", encoding="utf-8") as out,
        subprocess.Popen(
            args,
            cwd=LAB,
            stdin=subprocess.PIPE,
            stdout=out,
            stderr=subprocess.STDOUT,
            creationflags=creationflags,
        ) as process,
    ):
        try:
            deadline = time.monotonic() + 120
            while process.poll() is None and time.monotonic() < deadline:
                time.sleep(0.5)
                if "OVERWORLD_TEST_DONE" in log.read_text(encoding="utf-8", errors="replace"):
                    break
        finally:
            stop_lab(process, log)
    result = log.read_text(encoding="utf-8", errors="replace")
    if process.returncode or not passed(result):
        raise SystemExit(f"Lab failed. Inspect {log}")
    print(f"{result.count('POST_TEST OK')} checks passed", flush=True)


def main() -> None:
    world = "post-qa-" + uuid.uuid4().hex[:12]
    run(world, False)
    run(world, True)


if __name__ == "__main__":
    main()
