#!/usr/bin/env python3
"""Quick CLI analyzer for ForeverGo-report-*.zip bundles.

Summarizes device/driver/exit history, flags known failure signatures (WoW ERROR #109/#132,
X11 ClientSocket.write UI stall, VK_ERROR_DEVICE_LOST, thermal/OOM signals), and automatically
symbolizes DXVK d3d11.dll/dxgi.dll stack frames when matching .wcp archives exist locally.

Usage:
    python3 tools/analyze_report.py /path/to/ForeverGo-report-YYYYMMDD-HHMMSS.zip
"""

from __future__ import annotations

import pathlib
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile


# A report comes from a stranger: a small zip can unpack to gigabytes, and its text can hold terminal control codes.
MAX_ENTRY_BYTES = 8 * 1024 * 1024
MAX_DUMPS = 10


def printable(text: str) -> str:
    return re.sub(r"[\x00-\x08\x0b-\x1f\x7f-\x9f\u202a-\u202e\u2066-\u2069]", "?", text.replace("\r\n", "\n"))


def read_entry(zf: zipfile.ZipFile, name: str) -> str:
    try:
        with zf.open(name) as entry:
            return printable(entry.read(MAX_ENTRY_BYTES).decode("utf-8", errors="replace"))
    except (KeyError, zipfile.BadZipFile, RuntimeError, NotImplementedError):
        return ""


def find_matching_wcp(repo_root: pathlib.Path, dxvk_name: str) -> pathlib.Path | None:
    if not dxvk_name:
        return None
    comp_dir = repo_root / "app" / "src" / "main" / "assets" / "bundled_components"
    if not comp_dir.is_dir():
        return None
    candidate = comp_dir / f"dxvk-{dxvk_name}.wcp"
    if candidate.is_file():
        return candidate
    for f in comp_dir.glob("dxvk-*.wcp"):
        if dxvk_name in f.name:
            return f
    return None


def symbolize_dll_frames(
    wcp_path: pathlib.Path,
    dll_name: str,
    base_addr: int,
    addrs: list[int],
) -> dict[int, str]:
    zstd = shutil.which("zstd") or (
        "/opt/homebrew/bin/zstd" if pathlib.Path("/opt/homebrew/bin/zstd").exists() else None
    )
    objdump = shutil.which("llvm-objdump") or shutil.which("objdump") or (
        "/Library/Developer/CommandLineTools/usr/bin/objdump"
        if pathlib.Path("/Library/Developer/CommandLineTools/usr/bin/objdump").exists()
        else None
    )
    if not zstd or not objdump or not addrs:
        return {}

    resolved: dict[int, str] = {}
    with tempfile.TemporaryDirectory(prefix="fg_sym_") as tmp:
        tmp_path = pathlib.Path(tmp)
        p1 = subprocess.Popen([zstd, "-dc", str(wcp_path)], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        p2 = subprocess.Popen(["tar", "-xf", "-", "-C", str(tmp_path)], stdin=p1.stdout, stderr=subprocess.DEVNULL)
        assert p1.stdout is not None
        p1.stdout.close()
        p2.wait()
        p1.wait()

        dll_file = tmp_path / "system32" / dll_name
        if not dll_file.is_file():
            return {}

        hdr = subprocess.check_output([objdump, "-p", str(dll_file)], text=True, errors="replace")
        m_base = re.search(r"ImageBase\s+([0-9a-fA-F]+)", hdr)
        img_base = int(m_base.group(1), 16) if m_base else 0x180000000

        # Resolve each address by disassembling a small window before it to find its enclosing symbol.
        for addr in addrs:
            rva = addr - base_addr
            if rva < 0 or rva > 0x2000000:
                continue
            vma = img_base + rva
            start = max(img_base, vma - 0x400)
            out = subprocess.check_output(
                [objdump, "-d", f"--start-address={hex(start)}", f"--stop-address={hex(vma + 4)}", str(dll_file)],
                text=True,
                errors="replace",
            )
            syms = re.findall(r"^[0-9a-fA-F]+\s+<([^>]+)>:", out, re.M)
            if syms:
                sym = syms[-1]
                cxxfilt = shutil.which("c++filt")
                if cxxfilt:
                    try:
                        demangled = subprocess.check_output([cxxfilt, "-n", sym], text=True).strip()
                        if demangled:
                            sym = demangled
                    except Exception:
                        pass
                resolved[addr] = f"{sym} (RVA +{hex(rva)})"
    return resolved


def analyze(zip_path: pathlib.Path, repo_root: pathlib.Path) -> None:
    with zipfile.ZipFile(zip_path, "r") as zf:
        names = zf.namelist()
        summary = read_entry(zf, "summary.txt")
        gx_log = read_entry(zf, "game/Logs/gx.log")

        print("=" * 72)
        print(f"ForeverGo Report: {zip_path.name} ({len(names)} files)")
        print("=" * 72)

        dxvk_version = ""
        for line in summary.splitlines():
            if any(
                line.startswith(p)
                for p in (
                    "ForeverGo ",
                    "Device:",
                    "Chip:",
                    "GPU profile:",
                    "Graphics wrapper:",
                    "Graphics driver:",
                    "GPU renderer:",
                    "Resolution:",
                    "Memory page size:",
                    "Vulkan hardware:",
                    "Free storage:",
                    "Shader caches:",
                    "Last graphics launch:",
                    "Vulkan driver in the last launch:",
                    "Last game launch",
                )
            ):
                print(line)
                if "dxvk=" in line:
                    m = re.search(r"dxvk=([\w.+-]+)", line)
                    if m:
                        dxvk_version = m.group(1)

        # App exits section
        if "App exits" in summary:
            print("\n--- App Exits ---")
            in_exits = False
            for line in summary.splitlines():
                if line.startswith("App exits"):
                    in_exits = True
                    continue
                if in_exits:
                    if not line.strip():
                        break
                    print(" ", line)

        # Config.wtf section if present
        if "Game graphics config (Config.wtf)" in summary:
            print("\n--- Config.wtf (allowlisted) ---")
            in_cfg = False
            for line in summary.splitlines():
                if line.startswith("Game graphics config (Config.wtf)"):
                    in_cfg = True
                    continue
                if in_cfg:
                    if not line.strip():
                        break
                    print(" ", line)

        # Android ApplicationExitInfo history if present
        exit_reasons = read_entry(zf, "exit_reasons.txt").strip()
        if exit_reasons:
            print("\n--- Android Process Exit History ---")
            for line in exit_reasons.splitlines()[:20]:
                print(" ", line)

        # Telemetry summary if present
        for tname in ("telemetry.log", "telemetry.prev.log"):
            ttext = read_entry(zf, tname).strip()
            if ttext:
                tlines = ttext.splitlines()
                print(f"\n--- {tname} ({len(tlines)} samples; showing last 5) ---")
                for l in tlines[-5:]:
                    print(" ", l)

        # Wine flight / debug errors
        findings: list[str] = []
        for wname in ("wine_flight.log", "wine_flight.prev.log", "wine_debug.log"):
            wtext = read_entry(zf, wname)
            if not wtext:
                continue
            err_lines = [
                l
                for l in wtext.splitlines()
                if re.search(
                    r"(?i)(VK_ERROR_|device lost|gpu hang|kgsl|err:.*vulkan|err:.*d3d|fatal|SIGSEGV|SIGABRT)",
                    l,
                )
            ]
            if err_lines:
                findings.append(f"{wname}: {len(err_lines)} high-signal error line(s)")
                print(f"\n--- {wname} high-signal lines (last 10) ---")
                for l in err_lines[-10:]:
                    print(" ", l)

        # gx.log summary
        if gx_log:
            mem_lines = [l.strip() for l in gx_log.splitlines() if "Periodic Gpu Status Report" in l or "Crash Summary" in l]
            if mem_lines:
                print("\n--- gx.log highlights ---")
                for l in mem_lines[-5:]:
                    print(" ", l)

        # Stall dumps
        stall_names = sorted(n for n in names if n.startswith("crash_logs/stall_"))[-MAX_DUMPS:]
        for sname in stall_names:
            stext = read_entry(zf, sname)
            if "ClientSocket.write" in stext and "XServer.injectPointer" in stext:
                findings.append(f"{printable(sname)}: Android UI thread blocked in X11 ClientSocket.write() while holding XServer.lock()")
            elif "Main thread stall detected" in stext:
                m_sample = re.search(r"--- main thread after \d+ ms ---\n((?:    at .*\n){1,4})", stext)
                top = m_sample.group(1).strip().splitlines()[0].strip() if m_sample else "unknown"
                findings.append(f"{printable(sname)}: Main thread stall ({top})")

        # WoW Error dumps + automatic DXVK symbolization
        error_names = sorted(n for n in names if n.startswith("game/Errors/") and n.endswith(".txt"))[-MAX_DUMPS:]
        wcp_path = find_matching_wcp(repo_root, dxvk_version)
        for ename in error_names:
            etext = read_entry(zf, ename)
            m_err = re.search(r"(ERROR #\d+[^\n]*)", etext)
            m_freeze = re.search(r"(Freeze Detected: thread (\d+)[^\n]*)", etext)
            err_title = m_err.group(1).strip() if m_err else "Unknown WoW Error"
            if m_freeze:
                err_title += f" | {m_freeze.group(1).strip()}"
            findings.append(f"{printable(ename)}: {err_title}")

            # Extract module bases for d3d11.dll / dxgi.dll
            bases: dict[str, int] = {}
            for m in re.finditer(r'DBG-MODULE<([0-9a-fA-F]+)\s+[0-9a-fA-F]+\s+"([^"]+)"', etext):
                bases[m.group(2).lower()] = int(m.group(1), 16)

            if m_freeze:
                tid = m_freeze.group(2)
                m_stack = re.search(rf"--- Thread ID:\s*{tid}\b.*?\n((?:DBG-ADDR<[^\n]+\n)+)", etext)
                if m_stack:
                    stack_lines = m_stack.group(1).strip().splitlines()
                    print(f"\n--- {printable(ename)} Frozen Thread {tid} Stack ---")
                    by_dll: dict[str, list[int]] = {}
                    parsed_frames: list[tuple[int, str]] = []
                    for sl in stack_lines[:15]:
                        fm = re.search(r'DBG-ADDR<([0-9a-fA-F]+)>\("([^"]+)"\)', sl)
                        if fm:
                            addr = int(fm.group(1), 16)
                            mod = fm.group(2)
                            parsed_frames.append((addr, mod))
                            if mod.lower() in ("d3d11.dll", "dxgi.dll"):
                                by_dll.setdefault(mod.lower(), []).append(addr)

                    symbols: dict[int, str] = {}
                    if wcp_path:
                        for dll, addrs in by_dll.items():
                            if dll in bases:
                                symbols.update(symbolize_dll_frames(wcp_path, dll, bases[dll], addrs))

                    for addr, mod in parsed_frames:
                        sym = symbols.get(addr)
                        if sym:
                            print(f"  {mod}: {sym}")
                        else:
                            off = f" +{hex(addr - bases[mod.lower()])}" if mod.lower() in bases else ""
                            print(f"  {mod}{off} ({hex(addr)})")

        print("\n=== Automated Findings ===")
        if findings:
            for f in findings:
                print(f"  * {f}")
        else:
            print("  (no known error signatures matched)")


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: python3 tools/analyze_report.py <ForeverGo-report-*.zip>", file=sys.stderr)
        return 2
    zip_path = pathlib.Path(sys.argv[1]).expanduser().resolve()
    if not zip_path.is_file():
        print(f"File not found: {zip_path}", file=sys.stderr)
        return 1
    repo_root = pathlib.Path(__file__).resolve().parent.parent
    analyze(zip_path, repo_root)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
