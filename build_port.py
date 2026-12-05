# SPDX-License-Identifier: MPL-2.0
"""从 port 源码和资源构建 Minecraft 1.6.4 随身仓库。"""
import argparse
import json
import os
import subprocess
import tempfile
import zipfile
from pathlib import Path

WORK = Path(__file__).resolve().parent
SOURCE = WORK / "port"
RESOURCES = SOURCE / "resources"
GAME = Path(os.environ.get("APPDATA", str(Path.home()))) / ".minecraft"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--libraries", type=Path, default=GAME / "libraries")
    parser.add_argument("--mapped-jar", type=Path, default=WORK / "mapped.jar")
    args = parser.parse_args()
    dependencies = [args.mapped_jar]
    for name in ("lwjgl-2.9.0.jar", "asm-all-4.1.jar", "launchwrapper-1.8.jar", "guava-14.0.jar"):
        dependencies.append(next(args.libraries.rglob(name)))
    metadata = json.loads((RESOURCES / "mcmod.info").read_text(encoding="utf-8"))[0]
    output = WORK / f"PortableWarehouse-{metadata['mcversion']}-{metadata['version']}.jar"
    with tempfile.TemporaryDirectory(dir=WORK) as temp:
        classes = Path(temp) / "classes"
        classes.mkdir()
        subprocess.run([
            args.javac, "--release", "7", "-Xlint:-options", "-proc:none", "-encoding", "UTF-8",
            "-classpath", os.pathsep.join(map(str, dependencies)), "-d", str(classes),
            *map(str, sorted(SOURCE.glob("*.java")))
        ], check=True)
        built = Path(temp) / output.name
        with zipfile.ZipFile(built, "w", zipfile.ZIP_DEFLATED) as jar:
            jar.write(WORK / "LICENSE", "META-INF/LICENSE")
            for notice in sorted((WORK / "LICENSES").iterdir()):
                jar.write(notice, f"META-INF/LICENSES/{notice.name}")
            for root in (RESOURCES, classes):
                for path in sorted(root.rglob("*")):
                    if path.is_file():
                        jar.write(path, path.relative_to(root).as_posix())
        built.replace(output)
    print(output)


if __name__ == "__main__":
    main()
