"""Plays the shipped game to its three endings on a desktop machine, all at once.

1. gradle build clientSmokeJar   (player JAR with the nested Fabric API modules, and the test helper)
2. author_template.py            (authors the world, walks it, and injects it into the player JAR)
3. gradle runClientSmoke -PcontractSmokePhase=route, once per ending, each in its own .tmp/smoke/client-<ending>
   (see RouteSmokeTest: every step is interrupted by quitting, falling, nonsense and standing still)

Usage: python scripts/local_play.py [--gradle PATH] [--skip-build] [--ending COMPLETE|KILLED|POISON|CONSUMED]
Needs JAVA_HOME pointing to a Java 25 JDK. Never touches the player's own .minecraft.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ENDINGS = ('COMPLETE', 'KILLED', 'POISON', 'CONSUMED')
RECEIPT = 'schemaVersion=1\ncontractVersion=1\nacceptedAt=2026-11-01T18\\:00\\:00Z\nmethod=TYPED\ntypedText=De acuerdo\n'


def run(command, **extra):
    print('>', ' '.join(str(part) for part in command), flush=True)
    subprocess.run(command, cwd=ROOT, check=True, **extra)


def start(gradle, ending, extra, saves):
    folder = ROOT / f'.tmp/smoke/client-{ending}'
    shutil.rmtree(folder, ignore_errors=True)
    (folder / 'unallocated').mkdir(parents=True)
    (folder / 'unallocated/contract.properties').write_text(RECEIPT, encoding='utf-8')
    if saves:  # worlds an earlier version left behind, copied: the game must start a new one and leave these alone
        shutil.copytree(saves, folder / 'saves')
    log = open(folder / 'run.log', 'w', encoding='utf-8')
    return subprocess.Popen(gradle + ['runClientSmoke', '-x', 'jar', '-x', 'downloadAssets', '-PcontractSmokePhase=route',
                                      f'-ProuteEndings={ending}', f'-PsmokeRun={ending}'] + extra, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)


def finish(ending, game, silence=150):
    """Waits for the game. One that writes nothing for a while is frozen: only that game is ended, by the folder it runs in."""
    log = ROOT / f'.tmp/smoke/client-{ending}/run.log'
    while True:
        try:
            return game.wait(timeout=5)
        except subprocess.TimeoutExpired:
            # Before the first step there is only loading, which never keeps quiet for a minute.
            quiet = silence if 'UNALLOCATED route:' in log.read_text(encoding='utf-8', errors='replace') else 60
            if time.time() - log.stat().st_mtime > quiet and os.name == 'nt':
                query = (f"Get-CimInstance Win32_Process -Filter \"name='java.exe'\" | Where-Object {{$_.CommandLine -match 'client-{ending}\\b'}} | "
                         # Its threads first: a freeze of the game's own would otherwise look like one of the harness.
                         f"ForEach-Object {{ & \"$env:JAVA_HOME\\bin\\jstack.exe\" $_.ProcessId | Set-Content -Encoding utf8 '{ROOT / f'.tmp/smoke/frozen-{ending}.txt'}'; Stop-Process -Id $_.ProcessId -Force }}")
                print(f'{ending}: nothing written for {quiet} s; its threads are in .tmp/smoke/frozen-{ending}.txt', flush=True)
                subprocess.run(['powershell.exe', '-NoProfile', '-Command', query], check=False)
                return game.wait()


def play(gradle, ending, extra, saves):
    """One game to its ending. True when it got there."""
    folder = ROOT / f'.tmp/smoke/client-{ending}'
    for attempt in range(6):
        code = finish(ending, start(gradle, ending, extra, saves))
        text = (folder / 'run.log').read_text(encoding='utf-8', errors='replace')
        steps = re.findall(r'UNALLOCATED route: .*', text)
        if code == 0 or steps or attempt == 5:
            break
        # Seen on Hearth: with Fabric's test harness the client often dies (0xC0000005) or freezes before the first world. The same
        # JAR without the harness opened 12 of 12 times in a visible window. Never hidden.
        print(f'{ending}: the game never started (code {code}); starting it again', flush=True)
        for seen in [folder / 'run.log', *folder.glob('hs_err_pid*.log')]:
            shutil.copyfile(seen, ROOT / f'.tmp/smoke/never-started-{ending}-{attempt}-{seen.name}')
    ok = code == 0 and f'ending {ending} reached' in text
    print(f'{ending}: {"PASS" if ok else "FAIL"}  checks={len(steps)}  pictures={folder / "screenshots"}', flush=True)
    if not ok:
        print('\n'.join('  ' + line for line in re.findall(r'.*(?:AssertionError|FAILED|went wrong|unallocated.*Exception).*', text)[:8]))
        print('  last:', steps[-1] if steps else 'nothing', flush=True)
    return ok


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--gradle', default=os.environ.get('GRADLE', shutil.which('gradle') or 'gradle'))
    parser.add_argument('--skip-build', action='store_true', help='reuse the JAR already authored in build/libs')
    parser.add_argument('--ending', choices=ENDINGS + ('LATER', 'FIGHT'), action='append', help='only this ending (repeatable); LATER walks COMPLETE from the second visit on, FIGHT from the last console on')
    parser.add_argument('--hidden', action='store_true', help='never show the game windows')
    parser.add_argument('--lang', help='the language the game is played in, such as es_ec')
    parser.add_argument('--screen', help='window and interface scale, such as 1707x960@2')
    parser.add_argument('--saves', help='a saves folder to start the game with, copied')
    args = parser.parse_args()
    if not os.environ.get('JAVA_HOME'):
        sys.exit('Set JAVA_HOME to a Java 25 JDK first')
    gradle = [args.gradle, '--console=plain', '-PsmokeApiVersion=none']
    if not args.skip_build:
        run(gradle + ['build', 'clientSmokeJar', '-x', 'test'])
        shutil.rmtree(ROOT / '.tmp/smoke/template', ignore_errors=True)
        run([sys.executable, 'scripts/author_template.py'], env={**os.environ, 'CI': 'true'})
    run(gradle + ['downloadAssets', 'clientSmokeJar', '-x', 'jar'])  # once, or the parallel games fight over the same files
    extra = (['-PsmokeHidden'] if args.hidden else []) + ([f'-PsmokeLang={args.lang}'] if args.lang else []) + ([f'-PsmokeScreen={args.screen}'] if args.screen else [])
    endings = list(dict.fromkeys(args.ending or ENDINGS))
    with ThreadPoolExecutor(len(endings)) as games:  # each one starts again by itself, without waiting for the others
        failed = not all(list(games.map(lambda ending: play(gradle, ending, extra, args.saves), endings)))
    sys.exit(failed)


if __name__ == '__main__':
    main()
