"""Launch an isolated Minecraft 26.4 test client on a private Xvfb display.

Usage: python3 -I qa/run_client.py <label> <scenario> [--with-tally] [--address HOST:PORT] [--server LABEL]
       python3 -I qa/run_client.py <label> --vanilla [--address HOST:PORT]

Run ./gradlew qaClientLaunch first: it writes build/qa/client-launch.json. With a scenario the client has Fabric API
and the QA driver (src/clientqa), plus Tally's jar with --with-tally. With --vanilla it is Mojang's own client jar
with no loader and no mods, which joins the server and stays until qa/runs/<label>/stop appears; display.txt there
names the display for pictures and for x11_input.py.

Linux only; needs Xvfb, and Java 25 from JAVA_HOME or the PATH.

The client is kept light: a 2 GB heap, render distance 4, the lowest simulation distance and an 854x480
window. It starts its own Xvfb on a free display (:120 and up) with an environment that has no Wayland variables, X11
forced for SDL and GLFW, and a private empty XDG_RUNTIME_DIR, so no window can open on the desktop session. The first check after launch reads /proc/<pid>/environ to confirm it.
Results go to qa/runs/<label>: console.log, qa-result.json, run-summary.json and screenshots/.
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import time
from pathlib import Path

QA = Path(__file__).resolve().parent
PROJECT = QA.parent
JAVA = Path(os.environ["JAVA_HOME"]) / "bin/java" if "JAVA_HOME" in os.environ else Path(shutil.which("java") or "java")
LOOM_LAUNCH = PROJECT / ".gradle/loom-cache/launch.cfg"
FORBIDDEN = ("WAYLAND_DISPLAY", "WAYLAND_SOCKET", "EGL_PLATFORM")
WINDOW = "854x480"

parser = argparse.ArgumentParser()
parser.add_argument("label")
parser.add_argument("scenario", nargs="?")
parser.add_argument("--vanilla", action="store_true")
parser.add_argument("--with-tally", action="store_true")
parser.add_argument("--address", default="127.0.0.1:25594")
parser.add_argument("--server", default="main")
parser.add_argument("--username", default="TlOwner")
args = parser.parse_args()
if args.vanilla == bool(args.scenario):
    raise SystemExit("give either a scenario or --vanilla")

launch = json.loads((PROJECT / "build/qa/client-launch.json").read_text())
classpath = [Path(entry) for entry in launch["classpath"]]
if any(entry.name in ("main", "client") or entry.name.startswith("tally-0") for entry in classpath):
    raise SystemExit("the QA client's classpath already has Tally on it")
if args.with_tally:
    classpath.append(Path(launch["tally"]))
if args.vanilla:
    # Only what Mojang ships: no loader, no Fabric API, and the client jar as downloaded instead of Loom's split one.
    fabric_parts = ("fabric-", "asm-", "sponge-mixin", "mixinextras", "dev-launch-injector", "tally-", "minecraft-")
    classpath = [entry for entry in classpath if not entry.name.startswith(fabric_parts)]
    classpath.append(Path.home() / ".gradle/caches/fabric-loom/26.4/minecraft-client.jar")


def loom_settings():
    """The asset index and folder Loom downloaded, from its launch config."""
    sections, current = {}, None
    for line in LOOM_LAUNCH.read_text().splitlines():
        if not line.startswith("\t"):
            current = line.strip()
            sections[current] = []
        else:
            sections[current].append(line.strip())
    client_args = sections.get("clientArgs", [])
    return client_args[client_args.index("--assetIndex") + 1], client_args[client_args.index("--assetsDir") + 1]


asset_index, assets_dir = loom_settings()
game = QA / "runs" / args.label
for folder in ("config", "saves", "screenshots", "mods", "qa-out", "data", "natives"):
    if (game / folder).exists():
        shutil.rmtree(game / folder)
game.mkdir(parents=True, exist_ok=True)
(game / "natives").mkdir()
options = ("guiScale:2\npauseOnLostFocus:false\nrenderDistance:4\nsimulationDistance:5\nmaxFps:60\n"
           "onboardAccessibility:false\nrenderClouds:\"false\"\nfov:0.0\nskipMultiplayerWarning:true\n"
           "joinedFirstServer:true\ntutorialStep:none\n")
(game / "options.txt").write_text(options)
for stale in ("qa-result.json", "run-summary.json", "stop", "display.txt"):
    (game / stale).unlink(missing_ok=True)

server_dir = QA / "servers" / args.server
command = ["choom", "-n", "500", "--", str(JAVA), "-Xmx2G", "-XX:ActiveProcessorCount=4",
           f"-Dorg.lwjgl.system.SharedLibraryExtractPath={game / 'natives'}"]
if args.scenario:
    command += ["-Dfabric.client.gametest", "-Dfabric.client.gametest.timeout=12000", "-Dfabric.development=true",
                "-Dfabric.log.disableAnsi=true", f"-Dtally.qa.scenario={args.scenario}",
                f"-Dtally.qa.address={args.address}", f"-Dtally.qa.serverDir={server_dir}", f"-Dtally.qa.window={WINDOW}"]
command += ["-cp", os.pathsep.join(map(str, classpath)),
            "net.minecraft.client.main.Main" if args.vanilla else "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "--gameDir", str(game), "--version", "26.4", "--accessToken", "0", "--username", args.username,
            "--assetsDir", assets_dir, "--assetIndex", asset_index]
if args.vanilla:
    width, height = WINDOW.split("x")
    command += ["--width", width, "--height", height, "--quickPlayMultiplayer", args.address]


def free_display():
    for number in range(120, 200):
        if not Path(f"/tmp/.X{number}-lock").exists() and not Path(f"/tmp/.X11-unix/X{number}").exists():
            return number
    raise SystemExit("no free X display between :120 and :199")


def client_environment(display):
    """Only what the client needs: X11 on our Xvfb and nothing that reaches the desktop session."""
    env = {key: value for key, value in os.environ.items()
           if key not in FORBIDDEN + ("QT_QPA_PLATFORM", "GDK_BACKEND", "SDL_VIDEODRIVER", "SDL_VIDEO_DRIVER",
                                      "XAUTHORITY", "DISPLAY")
           and not key.startswith("QT_WAYLAND")}
    env["DISPLAY"] = f":{display}"
    env["XDG_SESSION_TYPE"] = "x11"
    runtime = game / "runtime"
    if runtime.exists():
        shutil.rmtree(runtime)
    runtime.mkdir(mode=0o700)
    env["XDG_RUNTIME_DIR"] = str(runtime)
    env["SDL_VIDEO_DRIVER"] = "x11"
    env["SDL_VIDEODRIVER"] = "x11"
    return env


display = free_display()
xvfb = subprocess.Popen(["Xvfb", f":{display}", "-screen", "0", "1280x800x24", "-nolisten", "tcp"],
                        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
for _ in range(100):
    if Path(f"/tmp/.X11-unix/X{display}").exists():
        break
    time.sleep(0.1)
else:
    xvfb.terminate()
    raise SystemExit(f"Xvfb :{display} didn't start")
(game / "display.txt").write_text(f":{display}\n")
env = client_environment(display)
if any(key in env for key in FORBIDDEN) or env["DISPLAY"] != f":{display}" or any(Path(env["XDG_RUNTIME_DIR"]).iterdir()):
    xvfb.terminate()
    raise SystemExit("refusing to launch: the client environment could reach the desktop session")

environ_check = {}
outcome = None
try:
    with (game / "console.log").open("w") as log:
        client = subprocess.Popen(command, cwd=game, env=env, stdout=log, stderr=subprocess.STDOUT)
        # Confirm from the running Java process itself (choom execs into it) that it has no Wayland variables.
        time.sleep(3)
        environ = Path(f"/proc/{client.pid}/environ")
        if environ.exists():
            entries = environ.read_bytes().split(b"\0")
            names = {entry.split(b"=", 1)[0].decode(errors="replace") for entry in entries if entry}
            found = sorted(name for name in names if name in FORBIDDEN or name.startswith("WAYLAND"))
            display_entry = next((entry.decode() for entry in entries if entry.startswith(b"DISPLAY=")), None)
            exe = os.readlink(f"/proc/{client.pid}/exe")
            environ_check = {"pid": client.pid, "exe": exe, "waylandEntries": found, "display": display_entry}
            if found:
                client.kill()
                raise SystemExit(f"client environment has Wayland entries {found}; killed it")
        try:
            deadline = time.monotonic() + 1800
            while client.poll() is None and not (game / "stop").exists():
                if time.monotonic() > deadline:
                    raise subprocess.TimeoutExpired(command, 1800)
                time.sleep(1)
            if client.poll() is None:
                client.terminate()
            outcome = client.wait(timeout=60)
        except subprocess.TimeoutExpired:
            client.kill()
            outcome = client.wait()
finally:
    xvfb.terminate()
    xvfb.wait(timeout=30)

summary = {"label": args.label, "scenario": args.scenario or "vanilla", "display": f":{display}", "username": args.username,
           "exit": outcome, "environCheck": environ_check,
           "mods": [{"file": entry.name, "sha256": hashlib.sha256(entry.read_bytes()).hexdigest()}
                    for entry in classpath if entry.name.startswith(("fabric-api-0", "tally-", "minecraft-client"))]}
result = game / "qa-result.json"
if result.exists():
    data = json.loads(result.read_text())
    summary["passed"] = data.get("passed")
    summary["failures"] = data.get("failures")
    summary["checks"] = len(data.get("checks", []))
(game / "run-summary.json").write_text(json.dumps(summary, indent=2))
print(json.dumps(summary, indent=1))
