"""Archive a stopped Minecraft world before applying an authorized map migration."""
import argparse
import os
from pathlib import Path
import tempfile
import zipfile


def backup(world, output):
    world = world.resolve(strict=True)
    output = output.resolve()
    if not (world / "level.dat").is_file() or output.is_relative_to(world):
        raise ValueError("Occorre un mondo con level.dat e una destinazione esterna al mondo.")
    if output.exists():
        raise FileExistsError(output)
    # Minecraft holds an exclusive file lock on this byte for the lifetime of the server.
    with (world / "session.lock").open("rb") as lock:
        if os.name == "nt":
            import msvcrt
            msvcrt.locking(lock.fileno(), msvcrt.LK_NBRLCK, 1)
        else:
            import fcntl
            fcntl.lockf(lock, fcntl.LOCK_SH | fcntl.LOCK_NB, 1)
        fd, tmp = tempfile.mkstemp(prefix=".napuli-", dir=output.parent)
        os.close(fd)
        try:
            with zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED, compresslevel=1) as archive:
                for entry in world.rglob("*"):
                    if entry.is_symlink() or entry.resolve().is_relative_to(world) is False:
                        raise ValueError(f"Collegamento esterno o simbolico: {entry}")
                    if entry.is_file() and entry != world / "session.lock":
                        archive.write(entry, entry.relative_to(world))
            with zipfile.ZipFile(tmp) as archive:
                bad = archive.testzip()
                if bad:
                    raise OSError(f"CRC errato: {bad}")
            # An atomic link also refuses a concurrently created destination.
            os.link(tmp, output)
        finally:
            Path(tmp).unlink(missing_ok=True)
    return output


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("world", type=Path)
    parser.add_argument("archive", type=Path)
    args = parser.parse_args()
    print(backup(args.world, args.archive))
